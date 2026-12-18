package com.example.cargotracker.booking.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.acceptance.InMemoryBookingSagaRepository;
import com.example.cargotracker.booking.application.internal.commands.ConfirmAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingAmendmentEscalations;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingCargoMovements;
import com.example.cargotracker.booking.application.sagas.BookingSaga;
import com.example.cargotracker.booking.domain.events.AmendmentRouteRedesignRequested;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentConfirmationRefusal;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.RouteReassignmentChange;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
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
    private final List<Object> events = new ArrayList<>();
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
            operations::add,
            events::add);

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

    @ParameterizedTest
    @CsvSource({"false, true, true", "true, true, true", "true, false, false", "false, false, false"})
    void 経路に影響する変更の承認だけが経路の再設計を依頼するイベントを1件出す(boolean price, boolean route, boolean published) {
        service.request(request(SHIPPER, AmendmentKind.CHANGE, version()));
        events.clear();

        service.decide(new DecideAmendmentCommand(
                BookingFixture.TRACKING_NUMBER.value(), 1, version(), true, price, route, "判断の理由", SALES));

        if (published) {
            assertThat(events)
                    .containsExactly(new AmendmentRouteRedesignRequested(
                            repository
                                    .findByTrackingNumber(BookingFixture.TRACKING_NUMBER)
                                    .orElseThrow()
                                    .id()
                                    .value(),
                            BookingFixture.TRACKING_NUMBER.value(),
                            1,
                            BookingFixture.terms().routingCaseNumber(),
                            BookingFixture.terms().routeVersionNo(),
                            new UtcInstant(NOW)));
        } else {
            assertThat(events).isEmpty();
        }
    }

    @Test
    void 却下と取消しの承認と成立しない判断は経路の再設計を依頼しない() {
        service.request(request(SHIPPER, AmendmentKind.CHANGE, version()));
        events.clear();

        service.decide(decision(SALES, false, version()));
        service.decide(decision(SHIPPER, true, version()));
        service.decide(decision(SALES, true, version() + 1));

        assertThat(events).isEmpty();
    }

    @Test
    void 経路の再設計が届いた変更中の予約を営業が確定すると確定済みに戻り1件残す() {
        amendingWithNewRoute(false, true);
        operations.clear();

        AmendmentConfirmationOutcome outcome = service.confirmAmendment(confirmation(SALES, version()));

        assertThat(outcome).isEqualTo(new AmendmentConfirmationOutcome.Confirmed());
        Booking after =
                repository.findByTrackingNumber(BookingFixture.TRACKING_NUMBER).orElseThrow();
        assertThat(after.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(after.agreedVersion().terms().routeVersionNo()).isEqualTo(2);
        assertThat(after.agreedVersion().confirmedBy()).isEqualTo(SALES.userId().value());
        assertThat(operations)
                .containsExactly(new BusinessOperationEntry(
                        BusinessOperation.BOOKING_AMENDMENT_CONFIRMED,
                        SALES,
                        BookingFixture.TRACKING_NUMBER.value(),
                        after.agreedVersion().versionNo(),
                        "AMENDING",
                        "CONFIRMED",
                        new UtcInstant(NOW)));
    }

    @Test
    void 確定できないときは予約を変えず残さない() {
        amendingWithNewRoute(false, true);
        operations.clear();

        assertThat(service.confirmAmendment(confirmation(SHIPPER, version())))
                .isEqualTo(new AmendmentConfirmationOutcome.Forbidden());
        assertThat(service.confirmAmendment(confirmation(SALES, version() + 1)))
                .isEqualTo(new AmendmentConfirmationOutcome.Stale());
        assertThat(service.confirmAmendment(new ConfirmAmendmentCommand("CTZZZZZZZZZZZZ", version(), SALES)))
                .isEqualTo(new AmendmentConfirmationOutcome.NotFound());
        assertThat(service.confirmAmendment(confirmation(
                        AuthenticatedActorFixture.salesHandling(SALES.userId(), new CompanyId(UUID.randomUUID())),
                        version())))
                .isEqualTo(new AmendmentConfirmationOutcome.OutOfScope());

        assertThat(operations).isEmpty();
        assertThat(repository
                        .findByTrackingNumber(BookingFixture.TRACKING_NUMBER)
                        .orElseThrow()
                        .status())
                .isEqualTo(BookingStatus.AMENDING);
    }

    @Test
    void 料金にも影響する変更や経路が替わっていない変更は確定を断り残さない() {
        amendingWithoutNewRoute(false, true);
        operations.clear();
        assertThat(service.confirmAmendment(confirmation(SALES, version())))
                .isEqualTo(new AmendmentConfirmationOutcome.Rejected(AmendmentConfirmationRefusal.ROUTE_NOT_RESOLVED));
        assertThat(operations).isEmpty();
    }

    @Test
    void 変更中でない予約の確定は断る() {
        assertThat(service.confirmAmendment(confirmation(SALES, version())))
                .isEqualTo(new AmendmentConfirmationOutcome.Rejected(AmendmentConfirmationRefusal.NOT_UNDER_AMENDMENT));
        assertThat(operations).isEmpty();
    }

    @Test
    void 申請の入口の前段は役割と存在と担当範囲と古い版を順に断る() {
        CompanyId other = new CompanyId(UUID.randomUUID());

        assertThat(service.request(request(SALES, AmendmentKind.CHANGE, version())))
                .isEqualTo(new AmendmentRequestOutcome.Forbidden());
        assertThat(service.request(new RequestAmendmentCommand(
                        "CTZZZZZZZZZZZZ", version(), AmendmentKind.CHANGE, "出荷の都合", SHIPPER)))
                .isEqualTo(new AmendmentRequestOutcome.NotFound());
        assertThat(service.request(request(
                        AuthenticatedActorFixture.shipper(SHIPPER.userId(), other), AmendmentKind.CHANGE, version())))
                .isEqualTo(new AmendmentRequestOutcome.OutOfScope());
        assertThat(service.request(request(SHIPPER, AmendmentKind.CHANGE, version() + 1)))
                .isEqualTo(new AmendmentRequestOutcome.Rejected(AmendmentRejection.STALE_VERSION));
    }

    @Test
    void 判断の入口の前段は役割と存在と担当範囲と申請の存在と古い版を順に断る() {
        service.request(request(SHIPPER, AmendmentKind.CHANGE, version()));
        CompanyId other = new CompanyId(UUID.randomUUID());

        assertThat(service.decide(decision(SHIPPER, true, version())))
                .isEqualTo(new AmendmentDecisionOutcome.Forbidden());
        assertThat(service.decide(
                        new DecideAmendmentCommand("CTZZZZZZZZZZZZ", 1, version(), true, false, false, "判断の理由", SALES)))
                .isEqualTo(new AmendmentDecisionOutcome.NotFound());
        assertThat(service.decide(
                        decision(AuthenticatedActorFixture.salesHandling(SALES.userId(), other), true, version())))
                .isEqualTo(new AmendmentDecisionOutcome.OutOfScope());
        assertThat(service.decide(new DecideAmendmentCommand(
                        BookingFixture.TRACKING_NUMBER.value(), 9, version(), true, false, false, "判断の理由", SALES)))
                .isEqualTo(new AmendmentDecisionOutcome.NotFound());
        assertThat(service.decide(decision(SALES, true, version() + 1)))
                .isEqualTo(new AmendmentDecisionOutcome.Rejected(AmendmentDecisionRejection.STALE_VERSION));
    }

    private void amendingWithNewRoute(boolean price, boolean route) {
        amendingWithoutNewRoute(price, route);
        Booking amending =
                repository.findByTrackingNumber(BookingFixture.TRACKING_NUMBER).orElseThrow();
        Booking assigned = ((RouteReassignmentChange.Changed) amending.reassignRoute(
                        BookingFixture.terms().routingCaseNumber(),
                        BookingFixture.terms().routeVersionNo(),
                        BookingFixture.terms().routeVersionNo() + 1,
                        UUID.randomUUID(),
                        new UtcInstant(NOW)))
                .booking();
        repository.saveRouteReassignment(assigned, UUID.randomUUID());
    }

    private void amendingWithoutNewRoute(boolean price, boolean route) {
        service.request(request(SHIPPER, AmendmentKind.CHANGE, version()));
        service.decide(new DecideAmendmentCommand(
                BookingFixture.TRACKING_NUMBER.value(), 1, version(), true, price, route, "判断の理由", SALES));
    }

    private static ConfirmAmendmentCommand confirmation(AuthenticatedActor operator, long version) {
        return new ConfirmAmendmentCommand(BookingFixture.TRACKING_NUMBER.value(), version, operator);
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
