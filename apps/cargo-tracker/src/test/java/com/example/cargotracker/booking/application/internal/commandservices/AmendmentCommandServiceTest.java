package com.example.cargotracker.booking.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.acceptance.InMemoryBookingSagaRepository;
import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingAmendmentEscalations;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingCargoMovements;
import com.example.cargotracker.booking.application.sagas.BookingSaga;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.interfaces.api.AmendmentEscalationReceipt;
import com.example.cargotracker.booking.interfaces.api.CargoCancellationReceipt;
import com.example.cargotracker.booking.interfaces.api.CargoCancellationRequest;
import com.example.cargotracker.booking.interfaces.api.CargoMovementGate;
import com.example.cargotracker.booking.interfaces.api.CargoMovementReceipt;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 予約の変更・取消しの申請と判断が、成立したときだけ監査記録に残ること（US-17 AC1。ADR-028。Bolt 68-1-3）。 */
class AmendmentCommandServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-01T03:00:00Z");
    private static final CompanyId COMPANY = new CompanyId(BookingFixture.SHIPPER_COMPANY);
    private static final AuthenticatedActor SHIPPER =
            AuthenticatedActorFixture.shipper(new UserId(BookingFixture.SHIPPER_APPROVER), COMPANY);
    private static final AuthenticatedActor SALES =
            AuthenticatedActorFixture.salesHandling(new UserId(BookingFixture.SALES), COMPANY);

    private final InMemoryBookingRepository repository = new InMemoryBookingRepository();
    private final InMemoryBookingSagaRepository sagaRepository = new InMemoryBookingSagaRepository();
    private final List<BusinessOperationEntry> operations = new ArrayList<>();
    private boolean cargoMoved;

    private final AmendmentCommandService service = new AmendmentCommandService(
            repository,
            sagaRepository,
            new TrackingCargoMovements(new CargoMovementGate() {
                @Override
                public CargoCancellationReceipt cancelBeforePickup(CargoCancellationRequest request) {
                    return cargoMoved
                            ? new CargoCancellationReceipt.CargoMoved()
                            : new CargoCancellationReceipt.Cancelled();
                }

                @Override
                public CargoMovementReceipt checkBeforePickup(CargoCancellationRequest request) {
                    return cargoMoved ? new CargoMovementReceipt.Moved() : new CargoMovementReceipt.NotMoved();
                }
            }),
            new TrackingAmendmentEscalations(request -> new AmendmentEscalationReceipt("SC-2026-0001")),
            Clock.fixed(NOW, ZoneOffset.UTC),
            operations::add);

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

    @ParameterizedTest
    @CsvSource({"CHANGE, BOOKING_CHANGE_REQUESTED", "CANCELLATION, BOOKING_CANCELLATION_REQUESTED"})
    void 申請を受け付けたら承認待ちとして1件残す(AmendmentKind kind, BusinessOperation operation) {
        service.request(request(SHIPPER, kind, version()));

        assertThat(operations).containsExactly(entry(operation, SHIPPER, null, "PENDING"));
    }

    @Test
    void 貨物が動いた後の申請は引き継いだ状態で残す() {
        cargoMoved = true;

        service.request(request(SHIPPER, AmendmentKind.CANCELLATION, version()));

        assertThat(operations)
                .containsExactly(entry(BusinessOperation.BOOKING_CANCELLATION_REQUESTED, SHIPPER, null, "ESCALATED"));
    }

    @Test
    void 受け付けなかった申請は残さない() {
        service.request(request(SALES, AmendmentKind.CHANGE, version()));
        service.request(request(SHIPPER, AmendmentKind.CHANGE, version() + 1));
        service.request(request(
                AuthenticatedActorFixture.shipper(SHIPPER.userId(), new CompanyId(UUID.randomUUID())),
                AmendmentKind.CHANGE,
                version()));

        service.request(
                new RequestAmendmentCommand("CTZZZZZZZZZZZZ", version(), AmendmentKind.CHANGE, "出荷の都合", SHIPPER));
        service.decide(decision(SALES, true, version()));

        assertThat(operations).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "CHANGE, true, BOOKING_CHANGE_APPROVED, APPROVED",
        "CHANGE, false, BOOKING_CHANGE_REJECTED, REJECTED",
        "CANCELLATION, true, BOOKING_CANCELLATION_APPROVED, APPROVED",
        "CANCELLATION, false, BOOKING_CANCELLATION_REJECTED, REJECTED"
    })
    void 承認と却下は申請の種類ごとに1件残す(AmendmentKind kind, boolean approve, BusinessOperation operation, String after) {
        service.request(request(SHIPPER, kind, version()));
        operations.clear();

        service.decide(decision(SALES, approve, version()));

        assertThat(operations).containsExactly(entry(operation, SALES, "PENDING", after));
    }

    @Test
    void 判断が成立しないときと引き継いだときは残さない() {
        service.request(request(SHIPPER, AmendmentKind.CANCELLATION, version()));
        operations.clear();

        service.decide(decision(SHIPPER, true, version()));
        service.decide(decision(SALES, true, version() + 1));
        cargoMoved = true;
        service.decide(decision(SALES, true, version()));
        service.decide(decision(SALES, true, version()));

        assertThat(operations).isEmpty();
    }

    private long version() {
        return repository
                .findByTrackingNumber(BookingFixture.TRACKING_NUMBER)
                .orElseThrow()
                .aggregateVersion();
    }

    private static RequestAmendmentCommand request(AuthenticatedActor operator, AmendmentKind kind, long version) {
        return new RequestAmendmentCommand(BookingFixture.TRACKING_NUMBER.value(), version, kind, "出荷の都合", operator);
    }

    private static DecideAmendmentCommand decision(AuthenticatedActor operator, boolean approve, long version) {
        return new DecideAmendmentCommand(
                BookingFixture.TRACKING_NUMBER.value(), 1, version, approve, false, false, "判断の理由", operator);
    }

    private static BusinessOperationEntry entry(
            BusinessOperation operation, AuthenticatedActor operator, String before, String after) {
        return new BusinessOperationEntry(
                operation, operator, BookingFixture.TRACKING_NUMBER.value(), 1, before, after, new UtcInstant(NOW));
    }
}
