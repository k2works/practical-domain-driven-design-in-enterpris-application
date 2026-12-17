package com.example.cargotracker.routing.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.routing.application.internal.queryservices.RoutingCaseQueryService;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.entities.RouteVersion;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteVersionStatus;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseSummary;
import io.cucumber.java.ja.ならば;

/**
 * 変更を取りやめた後の経路版の食い違いの事実を確かめるステップ（D-199。Bolt 106）。経路設計の案件の最新の経路版の状態を見る。
 * 案件はシナリオに 1 件。
 */
public class AmendmentCancelAftermathSteps {

    private final RoutingCaseQueryService queryService;

    public AmendmentCancelAftermathSteps(RoutingCaseQueryService queryService) {
        this.queryService = queryService;
    }

    @ならば("案件の最新の経路版は {int} で、状態は {string} である")
    public void 最新の経路版の状態(int routeVersionNo, String status) {
        RoutingCaseSummary summary =
                queryService.listPage(RoutingSteps.SCENARIO_DESIGNER, 1).items().getFirst();
        RoutingCase routingCase = queryService
                .findByNumber(summary.number(), RoutingSteps.SCENARIO_DESIGNER)
                .orElseThrow();
        RouteVersion latest = routingCase.routeVersion();
        RouteVersionStatus expected =
                switch (status) {
                    case "確定" -> RouteVersionStatus.CONFIRMED;
                    case "再設計要" -> RouteVersionStatus.REDESIGN_REQUIRED;
                    default -> throw new IllegalArgumentException("未定義の状態: " + status);
                };
        assertThat(latest.routeVersionNo()).isEqualTo(routeVersionNo);
        assertThat(latest.status()).isEqualTo(expected);
    }
}
