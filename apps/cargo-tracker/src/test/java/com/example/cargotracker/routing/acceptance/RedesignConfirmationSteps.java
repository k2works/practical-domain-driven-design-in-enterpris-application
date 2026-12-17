package com.example.cargotracker.routing.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.routing.application.internal.queryservices.RoutingCaseQueryService;
import com.example.cargotracker.routing.domain.events.RouteRedesignConfirmed;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.entities.RouteCandidate;
import com.example.cargotracker.routing.domain.model.entities.RouteVersion;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteVersionStatus;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseSummary;
import com.example.cargotracker.shared.acceptance.DeferredEventDelivery;
import io.cucumber.java.ja.かつ;
import java.util.List;

/**
 * 再設計の版の新候補の算出と確定（US-08 AC2・AC1。Bolt 84）の業務ルール層のステップ。算出・確定の操作は
 * {@link RoutingSteps}・{@link RouteConfirmationSteps} のステップを使い、ここは再設計の版に固有の確かめだけを持つ。
 */
public class RedesignConfirmationSteps {

    private final RoutingCaseQueryService queryService;
    private final DeferredEventDelivery eventDelivery;
    private int publishedBefore;

    public RedesignConfirmationSteps(RoutingCaseQueryService queryService, DeferredEventDelivery eventDelivery) {
        this.queryService = queryService;
        this.eventDelivery = eventDelivery;
    }

    @かつ("ここまでに発行されたイベントを数える")
    public void イベントを数える() {
        publishedBefore = eventDelivery.published().size();
    }

    @かつ("どの候補も最初の区間は実行済みで旧版の確定のときと同じである")
    public void 最初の区間は旧版と同じ() {
        RoutingCase routingCase = currentCase();
        RouteCandidate oldConfirmed = routingCase.confirmedCandidateOf(1).orElseThrow();
        List<RouteCandidate> candidates = routingCase.routeVersion().candidates();
        assertThat(candidates).isNotEmpty();
        assertThat(candidates)
                .allSatisfy(candidate -> assertThat(candidate.legs().getFirst())
                        .isEqualTo(oldConfirmed.legs().getFirst()));
    }

    @かつ("経路版 {int} は前の版 {int} と変更根拠 {string} を持つ")
    public void 前の版と変更根拠を持つ(int routeVersionNo, int previousNo, String rationale) {
        RouteVersion version = currentCase().routeVersions().get(routeVersionNo - 1);
        assertThat(version.redesignOrigin())
                .hasValueSatisfying(
                        origin -> assertThat(origin.previousRouteVersionNo()).isEqualTo(previousNo));
        assertThat(version.confirmation())
                .hasValueSatisfying(confirmation ->
                        assertThat(confirmation.rationale().text()).isEqualTo(rationale));
    }

    @かつ("経路版 {int} は旧版で、確定の記録と再設計要の記録が残っている")
    public void 旧版に記録が残っている(int routeVersionNo) {
        RouteVersion version = currentCase().routeVersions().get(routeVersionNo - 1);
        assertThat(version.status()).isEqualTo(RouteVersionStatus.SUPERSEDED);
        assertThat(version.confirmation()).isPresent();
        assertThat(version.redesign()).isPresent();
    }

    @かつ("再設計の確定で初回の確定のイベントは発行されず、再設計の確定のイベントが 1 回だけ発行される")
    public void 再設計の確定のイベントだけが発行される() {
        List<Object> added = eventDelivery
                .published()
                .subList(publishedBefore, eventDelivery.published().size());
        assertThat(added).hasSize(1).allMatch(RouteRedesignConfirmed.class::isInstance);
    }

    private RoutingCase currentCase() {
        List<RoutingCaseSummary> cases =
                queryService.listPage(RoutingSteps.SCENARIO_DESIGNER, 1).items();
        assertThat(cases).hasSize(1);
        return queryService
                .findByNumber(cases.getFirst().number(), RoutingSteps.SCENARIO_DESIGNER)
                .orElseThrow();
    }
}
