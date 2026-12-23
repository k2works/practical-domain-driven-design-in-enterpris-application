package com.example.cargotracker.tracking.application.internal.eventhandlers;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.BOOKING_ID;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.CONSIGNEE;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.SHIPPER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.STARTED_AT;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.at;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.schedule;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.interfaces.api.BookingAmendmentState;
import com.example.cargotracker.routing.domain.events.RouteRedesignConfirmed;
import com.example.cargotracker.routing.interfaces.api.RouteVersionLeg;
import com.example.cargotracker.routing.interfaces.api.RouteVersionLegQuery;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.tracking.acceptance.InMemoryTrackingRecordRepository;
import com.example.cargotracker.tracking.application.internal.commandservices.RouteReassignmentRefusalCases;
import com.example.cargotracker.tracking.application.internal.commandservices.SystemServiceCaseOpener;
import com.example.cargotracker.tracking.application.internal.outboundservices.acl.BookingAmendmentStates;
import com.example.cargotracker.tracking.application.internal.outboundservices.acl.RoutingScheduledLegs;
import com.example.cargotracker.tracking.domain.model.aggregates.CountingServiceCaseNumberIssuer;
import com.example.cargotracker.tracking.domain.model.aggregates.InMemoryServiceCaseRepository;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.BusinessCalendar;
import com.example.cargotracker.tracking.domain.model.valueobjects.BusinessDay;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServiceCaseKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServicePriority;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** DE-34 を受けた追跡の予定の置き換えの入口（US-08 AC1。Bolt 84-3）。再配信で直らない理由は例外にせず、予定を変えない。 */
class TrackingRouteRedesignEventHandlerTest {

    private final InMemoryTrackingRecordRepository repository = new InMemoryTrackingRecordRepository();
    private List<RouteVersionLeg> routeLegs = List.of(
            new RouteVersionLeg(
                    "V100",
                    new Location("JPTYO"),
                    new Location("KRPUS"),
                    at("2026-11-01T00:00:00Z"),
                    at("2026-11-03T00:00:00Z")),
            new RouteVersionLeg(
                    "V300",
                    new Location("KRPUS"),
                    new Location("USLAX"),
                    at("2026-11-05T00:00:00Z"),
                    at("2026-11-20T00:00:00Z")));
    private final InMemoryServiceCaseRepository serviceCases = new InMemoryServiceCaseRepository();
    /** 予約の変更中かどうかの照会の結果（既定は予約なし）。 */
    private Optional<BookingAmendmentState> bookingState = Optional.empty();

    private final TrackingRouteRedesignEventHandler handler = new TrackingRouteRedesignEventHandler(
            repository,
            new RoutingScheduledLegs(new RouteVersionLegQuery() {
                @Override
                public List<RouteVersionLeg> confirmedLegsOf(String caseNumber, int routeVersionNo) {
                    return routeLegs;
                }

                @Override
                public OptionalInt currentConfirmedVersionNo(String caseNumber) {
                    return OptionalInt.empty();
                }
            }),
            new RouteReassignmentRefusalCases(new SystemServiceCaseOpener(
                    serviceCases,
                    new CountingServiceCaseNumberIssuer(),
                    (from, to) -> calendar(),
                    Clock.fixed(Instant.parse("2026-11-02T01:00:00Z"), ZoneOffset.UTC))),
            new BookingAmendmentStates(trackingNumber -> bookingState));

    private static BusinessCalendar calendar() {
        ZoneId jst = ZoneId.of("Asia/Tokyo");
        List<BusinessDay> days = new ArrayList<>();
        for (LocalDate date = LocalDate.of(2026, 11, 1);
                !date.isAfter(LocalDate.of(2027, 1, 31));
                date = date.plusDays(1)) {
            boolean weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY;
            days.add(
                    weekend
                            ? BusinessDay.closed(date, jst, null)
                            : BusinessDay.open(date, LocalTime.of(9, 0), LocalTime.of(18, 0), jst, null));
        }
        return BusinessCalendar.of(days);
    }

    @Test
    void 追跡のある案件の再設計で予定を置き換える() {
        repository.save(started());

        handler.on(event(1, 2));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
        assertThat(only().originalEta()).isEqualTo(at("2026-11-20T00:00:00Z"));
    }

    @Test
    void 追跡のない案件と区間のない経路版と予定の規則に合わない区間は何もしない() {
        handler.on(event(1, 2));
        repository.save(started());

        routeLegs = List.of();
        handler.on(event(1, 2));
        routeLegs = List.of(
                new RouteVersionLeg(
                        "V100",
                        new Location("JPTYO"),
                        new Location("KRPUS"),
                        at("2026-11-01T00:00:00Z"),
                        at("2026-11-03T00:00:00Z")),
                new RouteVersionLeg(
                        "V300",
                        new Location("CNSHA"),
                        new Location("USLAX"),
                        at("2026-11-05T00:00:00Z"),
                        at("2026-11-20T00:00:00Z")));
        handler.on(event(1, 2));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(1);
    }

    @Test
    void 再配信と差し替え前の経路版の不一致は予定を変えない() {
        repository.save(started());
        handler.on(event(1, 2));

        handler.on(event(1, 2));
        handler.on(event(5, 6));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
        assertThat(only().aggregateVersion()).isEqualTo(1);
    }

    @Test
    void 差し替え前の経路版が一致しないときは再設計の有人案件を高の優先度で起票する() {
        repository.save(started());

        handler.on(event(5, 6));

        assertThat(serviceCases.cases.values()).singleElement().satisfies(serviceCase -> {
            assertThat(serviceCase.kind()).isEqualTo(ServiceCaseKind.REDESIGN);
            assertThat(serviceCase.priority()).isEqualTo(ServicePriority.HIGH);
            assertThat(serviceCase.cause())
                    .contains("RC-2026-0001", "経路版 6", "追跡", "現在の経路版 5", TRACKING_NUMBER.value());
        });
    }

    @Test
    void 再配信でも同じ有人案件を重ねて起票しない() {
        repository.save(started());

        handler.on(event(5, 6));
        handler.on(event(5, 6));

        assertThat(serviceCases.cases.values()).hasSize(1);
    }

    @Test
    void 経路版を置き換えた再配信と追跡のない案件では有人案件を起票しない() {
        handler.on(event(1, 2));
        repository.save(started());
        handler.on(event(1, 2));
        handler.on(event(1, 2));

        assertThat(serviceCases.cases.values()).isEmpty();
    }

    @Test
    void 変更の承認が起こした再設計は_予約が変更中でないと予定を置き換えない() {
        repository.save(started());
        bookingState = Optional.of(new BookingAmendmentState(false, 1, false));

        handler.on(amendmentEvent(1, 2));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(1);
    }

    @Test
    void 変更の承認が起こした再設計は_予約が変更中なら予定を置き換える() {
        repository.save(started());
        bookingState = Optional.of(new BookingAmendmentState(true, 1, false));

        handler.on(amendmentEvent(1, 2));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
    }

    @Test
    void 変更の承認が起こした再設計は_予約の合意がすでに新しい経路版なら予定を置き換える() {
        repository.save(started());
        bookingState = Optional.of(new BookingAmendmentState(false, 2, false));

        handler.on(amendmentEvent(1, 2));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
    }

    @Test
    void 変更の承認が起こした再設計でも_予約が引けないときは従来どおり予定を置き換える() {
        repository.save(started());

        handler.on(amendmentEvent(1, 2));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
    }

    @Test
    void 変更の承認によらない再設計は_予約が変更中でなくても予定を置き換える() {
        repository.save(started());
        bookingState = Optional.of(new BookingAmendmentState(false, 1, false));

        handler.on(event(1, 2));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
    }

    /** D-204（Bolt 118-1）。予約が変更中で新しい経路版を受けないとき、追跡の予定を予約の合意と違う経路版に置き換えない。 */
    @Test
    void 変更の承認によらない再設計は_予約が変更中で新しい経路版を受けないなら予定を置き換えない() {
        repository.save(started());
        bookingState = Optional.of(new BookingAmendmentState(true, 1, false));

        handler.on(event(1, 2));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(1);
    }

    /** D-204（Bolt 118-1）。変更中でも、予約の合意がすでに新しい経路版なら置き換える（予約が先に受けた順）。 */
    @Test
    void 変更の承認によらない再設計は_予約が変更中でも合意がすでに新しい経路版なら予定を置き換える() {
        repository.save(started());
        bookingState = Optional.of(new BookingAmendmentState(true, 2, false));

        handler.on(event(1, 2));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
    }

    /** D-204（Bolt 118-1）。変更中でも、承認した変更が経路に影響するなら、予約は新しい経路版を保留の版として受けるので、追跡も置き換える。 */
    @Test
    void 変更の承認によらない再設計は_変更中でも承認した変更が経路に影響するなら予定を置き換える() {
        repository.save(started());
        bookingState = Optional.of(new BookingAmendmentState(true, 1, true));

        handler.on(event(1, 2));

        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
    }

    private static RouteRedesignConfirmed amendmentEvent(int previous, int routeVersionNo) {
        RouteRedesignConfirmed base = event(previous, routeVersionNo);
        return new RouteRedesignConfirmed(
                base.routingCaseId(),
                base.caseNumber(),
                base.routeVersionNo(),
                base.previousRouteVersionNo(),
                base.quotationId(),
                base.transportRequestId(),
                base.transportRequestVersionNo(),
                base.approvedBy(),
                base.approvedAt(),
                base.referencedInfoVersions(),
                true);
    }

    private TrackingRecord only() {
        return repository.all().getFirst();
    }

    private static TrackingRecord started() {
        return TrackingRecord.start(TRACKING_NUMBER, BOOKING_ID, SHIPPER, CONSIGNEE, schedule(), STARTED_AT)
                .trackingRecord();
    }

    private static RouteRedesignConfirmed event(int previous, int routeVersionNo) {
        return new RouteRedesignConfirmed(
                UUID.randomUUID(),
                "RC-2026-0001",
                routeVersionNo,
                previous,
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                UUID.randomUUID(),
                at("2026-11-02T00:00:00Z"),
                List.of());
    }
}
