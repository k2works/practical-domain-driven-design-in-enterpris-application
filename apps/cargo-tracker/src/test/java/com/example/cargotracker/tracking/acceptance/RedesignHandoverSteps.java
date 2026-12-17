package com.example.cargotracker.tracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.acceptance.DeferredEventDelivery;
import com.example.cargotracker.tracking.domain.model.aggregates.InMemoryServiceCaseRepository;
import com.example.cargotracker.tracking.domain.model.aggregates.ServiceCase;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServicePriority;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;

/** 再設計の候補なしの有人案件への引き継ぎのステップ（US-08 AC4。Bolt 85）。 */
public class RedesignHandoverSteps {

    private final InMemoryServiceCaseRepository serviceCases;
    private final InMemoryTrackingRecordRepository trackingRecords;
    private final DeferredEventDelivery delivery;

    public RedesignHandoverSteps(
            InMemoryServiceCaseRepository serviceCases,
            InMemoryTrackingRecordRepository trackingRecords,
            DeferredEventDelivery delivery) {
        this.serviceCases = serviceCases;
        this.trackingRecords = trackingRecords;
        this.delivery = delivery;
    }

    @もし("経路の候補なしのイベントが遅れてもう一度届く")
    public void 候補なしのイベントが遅れて届く() {
        Object event = delivery.history().stream()
                .filter(published -> published.getClass().getSimpleName().endsWith("RouteCandidatesNotFound"))
                .findFirst()
                .orElseThrow();
        delivery.redeliver(event);
    }

    @ならば("再設計の候補なしの有人案件が {int} 件起票され、優先度は {string} で、内容に再設計と前の経路版 {int} と追跡番号がある")
    public void 再設計の有人案件(int count, String priority, int previousRouteVersionNo) {
        assertThat(serviceCases.cases.values()).hasSize(count);
        ServiceCase serviceCase = serviceCases.cases.values().iterator().next();
        assertThat(serviceCase.priority()).isEqualTo(priorityOf(priority));
        String trackingNumber =
                trackingRecords.all().getFirst().trackingNumber().value();
        assertThat(serviceCase.cause()).contains("再設計", "前の経路版 " + previousRouteVersionNo, trackingNumber);
    }

    @もし("経路の再設計の追従を拒否されたイベントが遅れてもう一度届く")
    public void 追従を拒否されたイベントが遅れて届く() {
        Object event = delivery.history().stream()
                .filter(published -> published.getClass().getSimpleName().endsWith("RouteReassignmentRefused"))
                .findFirst()
                .orElseThrow();
        delivery.redeliver(event);
    }

    @ならば("再設計のずれの有人案件が {int} 件起票され、優先度は {string} で、内容に {string} と {string} と追跡番号がある")
    public void 再設計のずれの有人案件(int count, String priority, String target, String routeVersion) {
        assertThat(serviceCases.cases.values()).hasSize(count);
        ServiceCase serviceCase = serviceCases.cases.values().iterator().next();
        assertThat(serviceCase.priority()).isEqualTo(priorityOf(priority));
        String trackingNumber =
                trackingRecords.all().getFirst().trackingNumber().value();
        assertThat(serviceCase.cause()).contains("再設計のずれ", target, routeVersion, trackingNumber);
    }

    private static ServicePriority priorityOf(String label) {
        return switch (label) {
            case "高" -> ServicePriority.HIGH;
            case "通常" -> ServicePriority.NORMAL;
            default -> throw new IllegalArgumentException("知らない優先度: " + label);
        };
    }
}
