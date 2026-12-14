package com.example.cargotracker.booking.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.acceptance.InMemoryBookingSagaRepository;
import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequoteAmendmentCommand;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationAmendmentRequotes;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingAmendmentEscalations;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingCargoMovements;
import com.example.cargotracker.booking.application.sagas.BookingSaga;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequoteRefusal;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.interfaces.api.AmendmentEscalationReceipt;
import com.example.cargotracker.booking.interfaces.api.CargoCancellationReceipt;
import com.example.cargotracker.booking.interfaces.api.CargoCancellationRequest;
import com.example.cargotracker.booking.interfaces.api.CargoMovementGate;
import com.example.cargotracker.booking.interfaces.api.CargoMovementReceipt;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequote;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequoteRequest;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequoteResult;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 料金に影響する変更の再見積りの依頼と、荷主の再承認の割当て（US-05 AC4、B-INV-08。Bolt 100-2）。再見積りは予約の行を押さえて判定し、
 * 見積りの公開 API に予約が合意している見積りの ID を渡す。再承認の割当ては、変更中の予約の料金に影響する変更のときだけ予約版を足す。
 */
class AmendmentPricingCommandServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-01T03:00:00Z");
    private static final CompanyId COMPANY = new CompanyId(BookingFixture.SHIPPER_COMPANY);
    private static final UserId SALES_USER = new UserId(BookingFixture.SALES);
    private static final AuthenticatedActor SHIPPER =
            AuthenticatedActorFixture.shipper(new UserId(BookingFixture.SHIPPER_APPROVER), COMPANY);
    private static final AuthenticatedActor SALES = AuthenticatedActorFixture.salesHandling(SALES_USER, COMPANY);
    private static final UUID NEW_QUOTATION = UUID.fromString("00000000-0000-0000-0000-00000000b002");
    private static final UUID NEW_APPROVER = UUID.fromString("00000000-0000-0000-0000-00000000d002");

    private final InMemoryBookingRepository repository = new InMemoryBookingRepository();
    private final InMemoryBookingSagaRepository sagaRepository = new InMemoryBookingSagaRepository();
    private final List<AmendmentRequoteRequest> requests = new ArrayList<>();
    private AmendmentRequoteResult quotationResult = new AmendmentRequoteResult.Requoted(2);

    private final AmendmentRequote quotation = request -> {
        requests.add(request);
        return quotationResult;
    };
    private final AmendmentPricingCommandService service =
            new AmendmentPricingCommandService(repository, new QuotationAmendmentRequotes(quotation));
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
    void 料金に影響する変更中の予約の再見積りは合意している見積りの_ID_を渡して提示した見積り番号を返す() {
        amend(true, false);

        assertThat(service.requote(command(SALES, version()))).isEqualTo(new AmendmentRequoteOutcome.Requoted(2));

        assertThat(requests).singleElement().satisfies(request -> {
            assertThat(request.quotationId()).isEqualTo(BookingFixture.QUOTATION);
            assertThat(request.transportRequestNumber())
                    .isEqualTo(BookingFixture.terms().transportRequestNumber());
            assertThat(request.lines()).hasSize(1);
            assertThat(request.currency()).isEqualTo("USD");
        });
    }

    @Test
    void 見積りが受け付けなかった結果は予約の結果として返す() {
        amend(true, false);
        quotationResult = new AmendmentRequoteResult.Rejected(AmendmentRequoteResult.Rejected.NOT_APPROVED);

        assertThat(service.requote(command(SALES, version())))
                .isEqualTo(new AmendmentRequoteOutcome.QuotationRefused("NOT_APPROVED"));

        quotationResult = new AmendmentRequoteResult.Invalid(
                List.of(new AmendmentRequoteResult.Violation("CURRENCY", "MISSING", 0)));
        assertThat(service.requote(command(SALES, version())))
                .isEqualTo(new AmendmentRequoteOutcome.Invalid(
                        List.of(new AmendmentRequoteOutcome.Violation("CURRENCY", "MISSING", 0))));
    }

    @Test
    void 再見積りを断る予約は見積りを呼ばない() {
        assertThat(service.requote(command(SALES, version())))
                .isEqualTo(new AmendmentRequoteOutcome.Refused(AmendmentRequoteRefusal.NOT_UNDER_AMENDMENT));
        amend(false, true);
        assertThat(service.requote(command(SALES, version())))
                .isEqualTo(new AmendmentRequoteOutcome.Refused(AmendmentRequoteRefusal.NO_PRICE_REQUOTE_NEEDED));
        assertThat(requests).isEmpty();
    }

    @Test
    void 営業担当者以外と担当の外と古い版と存在しない予約は断る() {
        amend(true, false);

        assertThat(service.requote(command(SHIPPER, version()))).isEqualTo(new AmendmentRequoteOutcome.Forbidden());
        assertThat(service.requote(command(AuthenticatedActorFixture.salesHandling(SALES_USER), version())))
                .isEqualTo(new AmendmentRequoteOutcome.OutOfScope());
        assertThat(service.requote(command(SALES, version() - 1))).isEqualTo(new AmendmentRequoteOutcome.Stale());
        assertThat(service.requote(
                        new RequoteAmendmentCommand("CTZZZZZZZZ9999", version(), List.of(), "USD", null, SALES)))
                .isEqualTo(new AmendmentRequoteOutcome.NotFound());
        assertThat(requests).isEmpty();
    }

    @Test
    void 再承認された見積りの割当ては変更中の予約に確定していない版を足し再配信は何もしない() {
        amend(true, false);
        UUID transportRequest = BookingFixture.TRANSPORT_REQUEST;

        assertThat(service.assignReapprovedQuotation(transportRequest, NEW_QUOTATION, NEW_APPROVER))
                .isEqualTo(QuotationReassignmentOutcome.REASSIGNED);
        assertThat(service.assignReapprovedQuotation(transportRequest, NEW_QUOTATION, NEW_APPROVER))
                .isEqualTo(QuotationReassignmentOutcome.ALREADY_REASSIGNED);

        Booking after = repository.findAll().getFirst();
        assertThat(after.status()).isEqualTo(BookingStatus.AMENDING);
        assertThat(after.currentVersion().terms().quotationId()).isEqualTo(NEW_QUOTATION);
        assertThat(after.agreedVersion().terms().quotationId()).isEqualTo(BookingFixture.QUOTATION);
        assertThat(after.versions()).hasSize(3);
    }

    @Test
    void 予約がない輸送要求と変更中でない予約と料金に影響しない変更には割り当てない() {
        assertThat(service.assignReapprovedQuotation(UUID.randomUUID(), NEW_QUOTATION, NEW_APPROVER))
                .isEqualTo(QuotationReassignmentOutcome.BOOKING_NOT_FOUND);
        assertThat(service.assignReapprovedQuotation(BookingFixture.TRANSPORT_REQUEST, NEW_QUOTATION, NEW_APPROVER))
                .isEqualTo(QuotationReassignmentOutcome.NOT_UNDER_AMENDMENT);
        amend(false, true);
        assertThat(service.assignReapprovedQuotation(BookingFixture.TRANSPORT_REQUEST, NEW_QUOTATION, NEW_APPROVER))
                .isEqualTo(QuotationReassignmentOutcome.PRICE_NOT_AFFECTED);
        assertThat(repository.findAll().getFirst().versions()).hasSize(2);
    }

    private void amend(boolean priceAffected, boolean routeAffected) {
        amendmentService.request(new RequestAmendmentCommand(
                BookingFixture.TRACKING_NUMBER.value(), version(), AmendmentKind.CHANGE, "揚地を変えたい", SHIPPER));
        amendmentService.decide(new DecideAmendmentCommand(
                BookingFixture.TRACKING_NUMBER.value(),
                1,
                version(),
                true,
                priceAffected,
                routeAffected,
                "受ける",
                SALES));
    }

    private long version() {
        return repository.findAll().getFirst().aggregateVersion();
    }

    private static RequoteAmendmentCommand command(AuthenticatedActor operator, long expectedVersion) {
        return new RequoteAmendmentCommand(
                BookingFixture.TRACKING_NUMBER.value(),
                expectedVersion,
                List.of(new RequoteAmendmentCommand.Line("海上運賃", new BigDecimal("1800.00"), null)),
                "USD",
                new UtcInstant(Instant.parse("2026-12-31T00:00:00Z")),
                operator);
    }
}
