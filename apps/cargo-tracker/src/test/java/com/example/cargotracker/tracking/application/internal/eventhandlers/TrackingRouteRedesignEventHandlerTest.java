package com.example.cargotracker.tracking.application.internal.eventhandlers;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.BOOKING_ID;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.CONSIGNEE;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.SHIPPER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.STARTED_AT;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.at;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.schedule;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.routing.domain.events.RouteRedesignConfirmed;
import com.example.cargotracker.routing.interfaces.api.RouteVersionLeg;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.tracking.acceptance.InMemoryTrackingRecordRepository;
import com.example.cargotracker.tracking.application.internal.outboundservices.acl.RoutingScheduledLegs;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import java.util.List;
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
    private final TrackingRouteRedesignEventHandler handler = new TrackingRouteRedesignEventHandler(
            repository, new RoutingScheduledLegs((caseNumber, routeVersionNo) -> routeLegs));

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
