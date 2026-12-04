package com.example.cargotracker.quotation.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.quotation.application.internal.queryservices.StaffQuotationQueryService;
import com.example.cargotracker.quotation.domain.events.QuotationRouteReplaced;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.shared.acceptance.DeferredEventDelivery;
import com.example.cargotracker.shared.acceptance.ScenarioContext;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import java.util.UUID;

/** 再設計で確定した新しい経路版の見積りへの割当て直し（US-08 AC1。DE-34・DE-35。Bolt 84-1）の確かめのステップ。 */
public class RouteReplacementSteps {

    private static final AuthenticatedActor OPERATOR = AuthenticatedActorFixture.salesHandling(
            new UserId(UUID.fromString("00000000-0000-0000-0000-000000000301")),
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000000002")));

    private final StaffQuotationQueryService staffQueryService;
    private final DeferredEventDelivery delivery;
    private final InMemoryTransportRequestRepository transportRequests;
    private final ScenarioContext context;

    public RouteReplacementSteps(
            StaffQuotationQueryService staffQueryService,
            DeferredEventDelivery delivery,
            InMemoryTransportRequestRepository transportRequests,
            ScenarioContext context) {
        this.staffQueryService = staffQueryService;
        this.delivery = delivery;
        this.transportRequests = transportRequests;
        this.context = context;
    }

    @ならば("見積り {int} は荷主承認待ちに戻り、荷主の承認の記録はない")
    public void 荷主承認待ちに戻り承認の記録はない(int quotationNo) {
        assertThat(staffQueryService.find(number(), quotationNo, OPERATOR)).hasValueSatisfying(quotation -> {
            assertThat(quotation.status()).isEqualTo(QuotationStatus.AWAITING_SHIPPER_APPROVAL);
            assertThat(quotation.shipperApproval()).isEmpty();
        });
    }

    @かつ("見積り {int} は承認済みのまま案件 {string} の経路版 {int} を指している")
    public void 承認済みのまま経路版を指す(int quotationNo, String caseNumber, int routeVersionNo) {
        assertThat(staffQueryService.find(number(), quotationNo, OPERATOR)).hasValueSatisfying(quotation -> {
            assertThat(quotation.status()).isEqualTo(QuotationStatus.APPROVED);
            assertThat(quotation.shipperApproval()).isPresent();
            assertThat(quotation.assignedRoute()).hasValueSatisfying(route -> {
                assertThat(route.routingCaseNumber()).isEqualTo(caseNumber);
                assertThat(route.routeVersionNo()).isEqualTo(routeVersionNo);
            });
        });
    }

    @ならば("見積りに経路版を差し替えたイベントが {int} 回だけ発行されている")
    public void 差し替えたイベントの回数(int times) {
        assertThat(delivery.history())
                .filteredOn(QuotationRouteReplaced.class::isInstance)
                .hasSize(times);
    }

    @もし("経路の再設計の確定のイベントが遅れてもう一度届く")
    public void 再設計の確定のイベントが遅れて届く() {
        Object event = delivery.history().stream()
                .filter(published -> published.getClass().getSimpleName().endsWith("RouteRedesignConfirmed"))
                .findFirst()
                .orElseThrow();
        delivery.redeliver(event);
    }

    private TransportRequestNumber number() {
        TransportRequest request = transportRequests
                .findById(new TransportRequestId(context.transportRequestId()))
                .orElseThrow();
        return request.number();
    }
}
