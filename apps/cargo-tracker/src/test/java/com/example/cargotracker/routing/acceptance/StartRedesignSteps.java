package com.example.cargotracker.routing.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.routing.application.internal.commands.StartRedesignCommand;
import com.example.cargotracker.routing.application.internal.commandservices.RedesignStartOutcome;
import com.example.cargotracker.routing.application.internal.commandservices.RoutingCaseCommandService;
import com.example.cargotracker.routing.application.internal.queryservices.RoutingCaseQueryService;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.entities.RouteVersion;
import com.example.cargotracker.routing.domain.model.valueobjects.Leg;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignReasonCode;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignStartRejectionReason;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteVersionStatus;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseSummary;
import com.example.cargotracker.shared.acceptance.DeferredEventDelivery;
import com.example.cargotracker.shared.domain.UserId;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 再設計を始める（US-08 AC3。Bolt 83）の業務ルール層のステップ。再設計要にする評価は {@link ConfirmedRouteEvaluationSteps} の
 * ステップを使う。案件はシナリオに 1 件。
 */
public class StartRedesignSteps {

    private static final UserId SALES = new UserId(UUID.fromString("00000000-0000-0000-0000-000000000301"));

    private static final Map<String, RedesignStartRejectionReason> REJECTIONS = Map.of(
            "経路設計者でない", RedesignStartRejectionReason.NOT_ROUTE_DESIGNER,
            "再設計要でない", RedesignStartRejectionReason.NOT_REDESIGN_REQUIRED,
            "すでに再設計を始めている", RedesignStartRejectionReason.ALREADY_STARTED);

    private static final Map<String, RedesignReasonCode> REASONS = Map.of(
            "期限超過", RedesignReasonCode.DEADLINE_EXCEEDED,
            "接続不足", RedesignReasonCode.CONNECTION_TOO_SHORT,
            "接続できない", RedesignReasonCode.NOT_CONNECTABLE,
            "航海の予定が使えない", RedesignReasonCode.VOYAGE_UNAVAILABLE);

    private final RoutingCaseCommandService commandService;
    private final RoutingCaseQueryService queryService;
    private final DeferredEventDelivery eventDelivery;
    private RedesignStartOutcome outcome;
    private int publishedBefore;

    public StartRedesignSteps(
            RoutingCaseCommandService commandService,
            RoutingCaseQueryService queryService,
            DeferredEventDelivery eventDelivery) {
        this.commandService = commandService;
        this.queryService = queryService;
        this.eventDelivery = eventDelivery;
    }

    @もし("経路設計者が再設計を始める")
    public void 経路設計者が再設計を始める() {
        start(RoutingSteps.ROUTE_DESIGNER, true);
    }

    @もし("経路設計者の役割を持たない利用者が再設計を始める")
    public void 経路設計者でない利用者が再設計を始める() {
        start(SALES, false);
    }

    @ならば("経路版 {int} は作成中で、前の版は {int}、再設計条件の理由は {string}、旧情報版は {string} である")
    public void 新しい経路版ができる(int routeVersionNo, int previousNo, String reasons, String infoVersions) {
        assertThat(outcome).isInstanceOfSatisfying(RedesignStartOutcome.Started.class, started -> {
            assertThat(started.routeVersionNo()).isEqualTo(routeVersionNo);
            assertThat(started.previousRouteVersionNo()).isEqualTo(previousNo);
        });
        RouteVersion version = currentCase().routeVersions().get(routeVersionNo - 1);
        assertThat(version.status()).isEqualTo(RouteVersionStatus.DRAFT);
        assertThat(version.redesignOrigin()).hasValueSatisfying(origin -> {
            assertThat(origin.previousRouteVersionNo()).isEqualTo(previousNo);
            assertThat(origin.condition().reasons()).isEqualTo(reasonsOf(reasons));
            assertThat(origin.condition().oldInfoVersions()).isEqualTo(List.of(infoVersions.split(",")));
        });
    }

    @かつ("経路版 {int} は再設計要のままで、候補 {int} の確定の記録と参照情報版 {string} が残っている")
    public void 旧版は変わらない(int routeVersionNo, int candidateNo, String infoVersions) {
        RoutingCase routingCase = currentCase();
        RouteVersion version = routingCase.routeVersions().get(routeVersionNo - 1);
        assertThat(version.status()).isEqualTo(RouteVersionStatus.REDESIGN_REQUIRED);
        assertThat(version.confirmation())
                .hasValueSatisfying(c -> assertThat(c.candidateNo()).isEqualTo(candidateNo));
        assertThat(routingCase.confirmedCandidateOf(routeVersionNo).orElseThrow().legs().stream()
                        .map(Leg::infoVersion)
                        .toList())
                .isEqualTo(List.of(infoVersions.split(",")));
    }

    @かつ("再設計の開始でイベントは発行されない")
    public void 再設計の開始でイベントは発行されない() {
        assertThat(eventDelivery.published()).hasSize(publishedBefore);
    }

    @ならば("再設計の開始は拒否され、理由は {string} である")
    public void 再設計の開始は拒否される(String reason) {
        assertThat(outcome).isEqualTo(new RedesignStartOutcome.Rejected(REJECTIONS.get(reason)));
    }

    @かつ("経路版は {int} つのままである")
    public void 経路版の数(int count) {
        assertThat(currentCase().routeVersions()).hasSize(count);
    }

    private void start(UserId operator, boolean designer) {
        publishedBefore = eventDelivery.published().size();
        outcome = commandService.startRedesign(
                new StartRedesignCommand(onlyCase().number(), currentCase().aggregateVersion(), operator, designer),
                RoutingSteps.handling(operator));
    }

    private static List<RedesignReasonCode> reasonsOf(String reasons) {
        return Arrays.stream(reasons.split(",")).map(REASONS::get).toList();
    }

    private RoutingCaseSummary onlyCase() {
        List<RoutingCaseSummary> cases =
                queryService.listPage(RoutingSteps.SCENARIO_DESIGNER, 1).items();
        assertThat(cases).hasSize(1);
        return cases.getFirst();
    }

    private RoutingCase currentCase() {
        return queryService
                .findByNumber(onlyCase().number(), RoutingSteps.SCENARIO_DESIGNER)
                .orElseThrow();
    }
}
