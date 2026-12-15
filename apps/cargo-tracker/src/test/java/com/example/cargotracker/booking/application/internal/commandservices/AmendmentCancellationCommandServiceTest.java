package com.example.cargotracker.booking.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.acceptance.InMemoryBookingSagaRepository;
import com.example.cargotracker.booking.application.internal.commands.CancelAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationAmendmentCancellations;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingAmendmentEscalations;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingCargoMovements;
import com.example.cargotracker.booking.application.sagas.BookingSaga;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentCancellationRefusal;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.interfaces.api.AmendmentEscalationReceipt;
import com.example.cargotracker.booking.interfaces.api.CargoCancellationReceipt;
import com.example.cargotracker.booking.interfaces.api.CargoCancellationRequest;
import com.example.cargotracker.booking.interfaces.api.CargoMovementGate;
import com.example.cargotracker.booking.interfaces.api.CargoMovementReceipt;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequoteCancellation;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 変更中の予約の取りやめ（US-05 AC4。Bolt 101-1、D-195）。営業担当者が担当企業の予約だけを、予約の行を押さえて判定し、古い画面からは
 * 受け付けない。取りやめるときは、同じトランザクションで見積りの公開 API を呼んで再見積りで作った新しい見積りを無効にし、監査に残す。
 */
class AmendmentCancellationCommandServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-01T03:00:00Z");
    private static final CompanyId COMPANY = new CompanyId(BookingFixture.SHIPPER_COMPANY);
    private static final UserId SALES_USER = new UserId(BookingFixture.SALES);
    private static final AuthenticatedActor SHIPPER =
            AuthenticatedActorFixture.shipper(new UserId(BookingFixture.SHIPPER_APPROVER), COMPANY);
    private static final AuthenticatedActor SALES = AuthenticatedActorFixture.salesHandling(SALES_USER, COMPANY);

    private final InMemoryBookingRepository repository = new InMemoryBookingRepository();
    private final InMemoryBookingSagaRepository sagaRepository = new InMemoryBookingSagaRepository();
    private final List<String> voidCalls = new ArrayList<>();
    private final List<BusinessOperationEntry> recorded = new ArrayList<>();

    private final AmendmentRequoteCancellation quotation = (transportRequestNumber, agreedQuotationId, operator) -> {
        voidCalls.add(transportRequestNumber + ":" + agreedQuotationId);
        return 1;
    };
    private final AmendmentCancellationCommandService service = new AmendmentCancellationCommandService(
            repository,
            new QuotationAmendmentCancellations(quotation),
            Clock.fixed(NOW, ZoneOffset.UTC),
            recorded::add);
    private final AmendmentCommandService amendmentService = new AmendmentCommandService(
            repository,
            sagaRepository,
            new TrackingCargoMovements(new CargoMovementGate() {
                @Override
                public CargoCancellationReceipt cancelBeforePickup(CargoCancellationRequest request) {
                    return new CargoCancellationReceipt.Cancelled();
                }

                @Override
                public CargoMovementReceipt checkBeforePickup(CargoCancellationRequest request) {
                    return new CargoMovementReceipt.NotMoved();
                }
            }),
            new TrackingAmendmentEscalations(request -> new AmendmentEscalationReceipt("SC-2026-0001")),
            Clock.fixed(NOW, ZoneOffset.UTC),
            entry -> {},
            event -> {});

    @BeforeEach
    void 追跡を始めた確定済みの予約がある() {
        Booking booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(NOW.minusSeconds(86400)))
                .booking();
        repository.save(booking, BookingFixture.SALES, BookingFixture.processedCommand(booking));
        sagaRepository.save(
                BookingSaga.start(booking.id(), booking.trackingNumber(), new UtcInstant(NOW.minusSeconds(86400)))
                        .complete());
    }

    @Test
    void 変更中の予約を取りやめると確定済みに戻り見積りの公開_API_で新しい見積りを無効にし監査に残す() {
        amend();

        assertThat(service.cancel(command(SALES, version()))).isEqualTo(new AmendmentCancellationOutcome.Cancelled());

        Booking after = repository.findAll().getFirst();
        assertThat(after.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(after.versions()).hasSize(3);
        assertThat(after.currentVersion().agreed()).isTrue();
        assertThat(after.currentVersion().terms()).isEqualTo(BookingFixture.terms());
        assertThat(voidCalls)
                .containsExactly(BookingFixture.terms().transportRequestNumber() + ":" + BookingFixture.QUOTATION);
        assertThat(recorded).singleElement().satisfies(entry -> {
            assertThat(entry.operation()).isEqualTo(BusinessOperation.BOOKING_AMENDMENT_CANCELLED);
            assertThat(entry.targetId()).isEqualTo(BookingFixture.TRACKING_NUMBER.value());
            assertThat(entry.targetVersion()).isEqualTo(3);
            assertThat(entry.beforeState()).isEqualTo(BookingStatus.AMENDING.name());
            assertThat(entry.afterState()).isEqualTo(BookingStatus.CONFIRMED.name());
        });
    }

    @Test
    void 変更中でない予約は取りやめを断り見積りを呼ばず監査に残さない() {
        assertThat(service.cancel(command(SALES, version())))
                .isEqualTo(new AmendmentCancellationOutcome.Rejected(AmendmentCancellationRefusal.NOT_UNDER_AMENDMENT));

        assertThat(voidCalls).isEmpty();
        assertThat(recorded).isEmpty();
        assertThat(repository.findAll().getFirst().versions()).hasSize(1);
    }

    @Test
    void 営業担当者以外と担当の外と古い版と存在しない予約は断る() {
        amend();

        assertThat(service.cancel(command(SHIPPER, version()))).isEqualTo(new AmendmentCancellationOutcome.Forbidden());
        assertThat(service.cancel(command(AuthenticatedActorFixture.salesHandling(SALES_USER), version())))
                .isEqualTo(new AmendmentCancellationOutcome.OutOfScope());
        assertThat(service.cancel(command(SALES, version() - 1))).isEqualTo(new AmendmentCancellationOutcome.Stale());
        assertThat(service.cancel(new CancelAmendmentCommand("CTZZZZZZZZ9999", version(), SALES)))
                .isEqualTo(new AmendmentCancellationOutcome.NotFound());

        assertThat(voidCalls).isEmpty();
        assertThat(recorded).isEmpty();
        assertThat(repository.findAll().getFirst().status()).isEqualTo(BookingStatus.AMENDING);
    }

    private void amend() {
        amendmentService.request(new RequestAmendmentCommand(
                BookingFixture.TRACKING_NUMBER.value(), version(), AmendmentKind.CHANGE, "揚地を変えたい", SHIPPER));
        amendmentService.decide(new DecideAmendmentCommand(
                BookingFixture.TRACKING_NUMBER.value(), 1, version(), true, true, false, "受ける", SALES));
    }

    private long version() {
        return repository.findAll().getFirst().aggregateVersion();
    }

    private static CancelAmendmentCommand command(AuthenticatedActor operator, long expectedVersion) {
        return new CancelAmendmentCommand(BookingFixture.TRACKING_NUMBER.value(), expectedVersion, operator);
    }
}
