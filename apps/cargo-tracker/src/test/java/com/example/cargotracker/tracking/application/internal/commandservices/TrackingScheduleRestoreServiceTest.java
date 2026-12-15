package com.example.cargotracker.tracking.application.internal.commandservices;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.BOOKING_ID;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.CONSIGNEE;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.SHIPPER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.STARTED_AT;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.at;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.schedule;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.twoLegs;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.routing.interfaces.api.RouteVersionLeg;
import com.example.cargotracker.routing.interfaces.api.RouteVersionLegQuery;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.acceptance.InMemoryTrackingRecordRepository;
import com.example.cargotracker.tracking.application.internal.outboundservices.acl.RoutingScheduledLegs;
import com.example.cargotracker.tracking.domain.model.aggregates.CountingServiceCaseNumberIssuer;
import com.example.cargotracker.tracking.domain.model.aggregates.InMemoryServiceCaseRepository;
import com.example.cargotracker.tracking.domain.model.aggregates.ScheduleReassignmentChange;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.BusinessCalendar;
import com.example.cargotracker.tracking.domain.model.valueobjects.BusinessDay;
import com.example.cargotracker.tracking.domain.model.valueobjects.Schedule;
import com.example.cargotracker.tracking.domain.model.valueobjects.ScheduledLeg;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 予約の変更の取りやめで、追跡の予定を予約が戻る経路版へ戻す入力ポート（US-05 AC4。Bolt 101-3、D-198）。 */
class TrackingScheduleRestoreServiceTest {

    private static final UserId OPERATOR = new UserId(UUID.randomUUID());

    private final InMemoryTrackingRecordRepository repository = new InMemoryTrackingRecordRepository();
    private final InMemoryServiceCaseRepository serviceCases = new InMemoryServiceCaseRepository();
    private List<RouteVersionLeg> versionOneLegs = twoLegs().stream()
            .map(leg -> new RouteVersionLeg(
                    leg.voyageNumber(), leg.load(), leg.discharge(), leg.departureAt(), leg.arrivalAt()))
            .toList();
    private final TrackingScheduleRestoreService service = new TrackingScheduleRestoreService(
            repository,
            new RoutingScheduledLegs(new RouteVersionLegQuery() {
                @Override
                public List<RouteVersionLeg> confirmedLegsOf(String caseNumber, int routeVersionNo) {
                    return routeVersionNo == 1 ? versionOneLegs : List.of();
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
                    Clock.fixed(Instant.parse("2026-11-02T01:00:00Z"), ZoneOffset.UTC))));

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
    void 新しい経路版の予定を予約が戻る経路版へ戻す() {
        repository.save(onVersionTwo());

        TrackingScheduleRestoreOutcome outcome = service.restore(BOOKING_ID, TRACKING_NUMBER, 1, OPERATOR);

        assertThat(outcome).isEqualTo(TrackingScheduleRestoreOutcome.RESTORED);
        assertThat(only().schedule().routeVersionNo()).isEqualTo(1);
        assertThat(only().originalEta()).isEqualTo(twoLegs().getLast().arrivalAt());
    }

    @Test
    void すでに戻した経路版なら何もしない() {
        repository.save(onVersionTwo());
        service.restore(BOOKING_ID, TRACKING_NUMBER, 1, OPERATOR);

        TrackingScheduleRestoreOutcome outcome = service.restore(BOOKING_ID, TRACKING_NUMBER, 1, OPERATOR);

        assertThat(outcome).isEqualTo(TrackingScheduleRestoreOutcome.UNCHANGED);
        assertThat(only().aggregateVersion()).isEqualTo(1);
    }

    @Test
    void 戻す先の区間が予定の規則に合わないときは置き換えず有人案件を起票する() {
        repository.save(onVersionTwo());
        versionOneLegs = List.of(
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

        TrackingScheduleRestoreOutcome outcome = service.restore(BOOKING_ID, TRACKING_NUMBER, 1, OPERATOR);

        assertThat(outcome).isEqualTo(TrackingScheduleRestoreOutcome.NOT_RESTORED);
        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
        assertThat(serviceCases.cases.values()).hasSize(1);
    }

    @Test
    void 戻す先の区間が取れないときは置き換えず有人案件を起票する() {
        repository.save(onVersionTwo());

        TrackingScheduleRestoreOutcome outcome = service.restore(BOOKING_ID, TRACKING_NUMBER, 7, OPERATOR);

        assertThat(outcome).isEqualTo(TrackingScheduleRestoreOutcome.NOT_RESTORED);
        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
        assertThat(serviceCases.cases.values()).hasSize(1);
    }

    @Test
    void 追跡が始まっていない予約や別の予約の追跡番号では何もしない() {
        TrackingScheduleRestoreOutcome notStarted = service.restore(BOOKING_ID, TRACKING_NUMBER, 1, OPERATOR);
        repository.save(onVersionTwo());
        TrackingScheduleRestoreOutcome otherBooking = service.restore(UUID.randomUUID(), TRACKING_NUMBER, 1, OPERATOR);

        assertThat(notStarted).isEqualTo(TrackingScheduleRestoreOutcome.TRACKING_NOT_STARTED);
        assertThat(otherBooking).isEqualTo(TrackingScheduleRestoreOutcome.TRACKING_NOT_STARTED);
        assertThat(only().schedule().routeVersionNo()).isEqualTo(2);
        assertThat(serviceCases.cases.values()).isEmpty();
    }

    @Test
    void 同じ追跡番号の再配信でも有人案件を重ねて起票しない() {
        repository.save(onVersionTwo());
        versionOneLegs = List.of();

        service.restore(BOOKING_ID, TRACKING_NUMBER, 1, OPERATOR);
        service.restore(BOOKING_ID, TRACKING_NUMBER, 1, OPERATOR);

        assertThat(serviceCases.cases.values()).hasSize(1);
    }

    private TrackingRecord only() {
        return repository.all().getFirst();
    }

    /** 経路の再設計の確定で、予定が新しい経路版（2）に入れ替わった追跡。最後の区間の到着予定だけが変わる。 */
    private static TrackingRecord onVersionTwo() {
        TrackingRecord started = TrackingRecord.start(
                        TRACKING_NUMBER, BOOKING_ID, SHIPPER, CONSIGNEE, schedule(), STARTED_AT)
                .trackingRecord();
        ScheduledLeg first = twoLegs().getFirst();
        ScheduledLeg last = twoLegs().getLast();
        Schedule versionTwo = new Schedule(
                "RC-2026-0001",
                2,
                List.of(
                        first,
                        new ScheduledLeg(
                                last.voyageNumber(),
                                last.load(),
                                last.discharge(),
                                last.departureAt(),
                                at("2026-11-25T00:00:00Z"))));
        if (started.reassignSchedule("RC-2026-0001", 1, versionTwo)
                instanceof ScheduleReassignmentChange.Changed(TrackingRecord changed)) {
            return changed;
        }
        throw new IllegalStateException("テストの前提: 経路版 2 へ置き換わる");
    }
}
