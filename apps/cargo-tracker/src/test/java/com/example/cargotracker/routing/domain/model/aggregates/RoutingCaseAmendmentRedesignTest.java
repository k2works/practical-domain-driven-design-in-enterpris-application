package com.example.cargotracker.routing.domain.model.aggregates;

import static com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseTest.at;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.routing.domain.events.RouteRedesignRequired;
import com.example.cargotracker.routing.domain.model.entities.RouteVersion;
import com.example.cargotracker.routing.domain.model.valueobjects.Leg;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignReasonCode;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignRecord;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteVersionStatus;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 予約の変更の承認（経路に影響する）を受けた、確定した経路版の再設計の依頼（US-05 AC4、US-08。Bolt 99-2）。外部情報の更新による評価
 * （{@code evaluateConfirmedRoute}）と同じく、確定した版を再設計要にして DE-06 を返す。理由の区分は「変更の承認による再設計」。
 */
class RoutingCaseAmendmentRedesignTest {

    private static final UtcInstant REQUESTED_AT = at("2026-10-09T02:00:00Z");

    @Test
    void 確定した経路版は再設計要になり確定の記録と候補を残してDE06を返す() {
        RoutingCase routingCase = RoutingCaseFixture.confirmed().routingCase();
        RouteVersion before = routingCase.routeVersion();

        Optional<RouteRedesignRequired> event = routingCase.requestRedesignForAmendment(1, REQUESTED_AT);

        RouteVersion after = routingCase.routeVersion();
        assertThat(after.status()).isEqualTo(RouteVersionStatus.REDESIGN_REQUIRED);
        assertThat(after.redesign())
                .contains(new RedesignRecord(REQUESTED_AT, List.of(RedesignReasonCode.AMENDMENT_REQUESTED)));
        assertThat(after.candidates()).isEqualTo(before.candidates());
        assertThat(after.confirmation()).isEqualTo(before.confirmation());
        assertThat(event)
                .contains(new RouteRedesignRequired(
                        routingCase.id().value(),
                        routingCase.number().text(),
                        1,
                        routingCase.quotationId(),
                        routingCase.transportRequestId(),
                        routingCase.transportRequestVersionNo(),
                        REQUESTED_AT,
                        List.of("AMENDMENT_REQUESTED"),
                        routingCase.confirmedCandidateOf(1).orElseThrow().legs().stream()
                                .map(Leg::infoVersion)
                                .toList()));
    }

    @Test
    void 再設計の依頼の後は再設計を始められる() {
        RoutingCase routingCase = RoutingCaseFixture.confirmed().routingCase();
        routingCase.requestRedesignForAmendment(1, REQUESTED_AT);

        RouteVersion started = routingCase.startRedesign(RoutingCaseConfirmationTest.ROUTE_DESIGNER);

        assertThat(started.routeVersionNo()).isEqualTo(2);
        assertThat(started.redesignOrigin().orElseThrow().previousRouteVersionNo())
                .isEqualTo(1);
    }

    @Test
    void すでに再設計要の経路版は何もしない() {
        RedesignRecord redesign =
                new RedesignRecord(at("2026-10-07T05:00:00Z"), List.of(RedesignReasonCode.DEADLINE_EXCEEDED));
        RoutingCase routingCase = RoutingCaseFixture.redesignRequired(redesign);
        RouteVersion before = routingCase.routeVersion();

        assertThat(routingCase.requestRedesignForAmendment(1, REQUESTED_AT)).isEmpty();
        assertThat(routingCase.routeVersion()).isEqualTo(before);
    }

    @Test
    void 依頼の経路版が最新の経路版でなければ何もしない() {
        RoutingCase routingCase = RoutingCaseFixture.confirmed().routingCase();
        RouteVersion before = routingCase.routeVersion();

        assertThat(routingCase.requestRedesignForAmendment(2, REQUESTED_AT)).isEmpty();
        assertThat(routingCase.routeVersion()).isEqualTo(before);
    }

    @Test
    void 確定していない経路版は何もしない() {
        RoutingCase draft = RoutingCaseTest.open();

        assertThat(draft.requestRedesignForAmendment(1, REQUESTED_AT)).isEmpty();
        assertThat(draft.routeVersion().status()).isEqualTo(RouteVersionStatus.DRAFT);
    }

    @Test
    void 依頼の経路版が確定した最新の経路版と違うときは依頼を受けられない確定者を返す() {
        RoutingCase routingCase = RoutingCaseFixture.confirmed().routingCase();

        assertThat(routingCase.amendmentRedesignIgnoredBy(2))
                .contains(
                        routingCase.routeVersion().confirmation().orElseThrow().approvedBy());
    }

    @Test
    void 依頼の経路版が確定した最新の経路版と同じなら受けられるので返さない() {
        RoutingCase routingCase = RoutingCaseFixture.confirmed().routingCase();

        assertThat(routingCase.amendmentRedesignIgnoredBy(1)).isEmpty();
    }

    @Test
    void 再設計要や確定していない最新の経路版は食い違いとして返さない() {
        RedesignRecord redesign =
                new RedesignRecord(at("2026-10-07T05:00:00Z"), List.of(RedesignReasonCode.DEADLINE_EXCEEDED));

        assertThat(RoutingCaseFixture.redesignRequired(redesign).amendmentRedesignIgnoredBy(2))
                .isEmpty();
        assertThat(RoutingCaseTest.open().amendmentRedesignIgnoredBy(2)).isEmpty();
    }
}
