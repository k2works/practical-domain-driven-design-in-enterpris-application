package com.example.cargotracker.routing.application.internal.eventhandlers;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.quotation.interfaces.api.RouteRedesignNotificationReceipt;
import com.example.cargotracker.quotation.interfaces.api.RouteRedesignNotificationRequest;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacementReceipt;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacementRequest;
import com.example.cargotracker.routing.acceptance.InMemoryRoutingCaseRepository;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.QuotationRouteRedesigns;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.QuotationRouteReplacements;
import com.example.cargotracker.routing.domain.events.RouteReassignmentRefused;
import com.example.cargotracker.routing.domain.events.RouteRedesignConfirmed;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseFixture;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignReasonCode;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignRecord;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * DE-34 を受けて見積りの経路版を差し替える listener（US-08 AC1。Bolt 84-1）。週全体のレビューの指摘: DE-06（再設計要）が DE-34 より先に
 * 届くと、見積りはまだ旧版を指していて印を付けられず、そのあと差し替えで印のない版になる。DE-05 の listener と同じく、案件の行を押さえて読み、
 * 差し替えた後に再設計要の記録があれば続けて伝える。
 */
class QuotationRouteReplacementEventHandlerTest {

    private static final RedesignRecord REDESIGN = new RedesignRecord(
            new UtcInstant(Instant.parse("2026-10-07T06:00:00Z")), List.of(RedesignReasonCode.DEADLINE_EXCEEDED));

    private final List<RoutingCaseNumber> locked = new ArrayList<>();
    private final InMemoryRoutingCaseRepository repository = new InMemoryRoutingCaseRepository() {
        @Override
        public Optional<RoutingCase> findByNumberForRouteAssignment(RoutingCaseNumber number) {
            locked.add(number);
            return super.findByNumberForRouteAssignment(number);
        }
    };
    private final List<RouteReplacementRequest> replacements = new ArrayList<>();
    private RouteReplacementReceipt replacementReceipt = new RouteReplacementReceipt.Replaced();
    private final List<RouteRedesignNotificationRequest> redesignRequests = new ArrayList<>();
    private final List<Object> published = new ArrayList<>();
    private final QuotationRouteReplacementEventHandler handler = new QuotationRouteReplacementEventHandler(
            repository,
            new QuotationRouteReplacements(request -> {
                replacements.add(request);
                return replacementReceipt;
            }),
            new QuotationRouteRedesigns(request -> {
                redesignRequests.add(request);
                return new RouteRedesignNotificationReceipt.Marked(1);
            }),
            published::add);

    private static RouteRedesignConfirmed event(RoutingCase routingCase) {
        return new RouteRedesignConfirmed(
                routingCase.id().value(),
                routingCase.number().text(),
                1,
                0,
                routingCase.quotationId(),
                UUID.randomUUID(),
                1,
                UUID.randomUUID(),
                new UtcInstant(Instant.parse("2026-10-07T05:00:00Z")),
                List.of());
    }

    @Test
    void 案件の行を押さえて読む() {
        RoutingCase routingCase = RoutingCaseFixture.confirmed().routingCase();
        repository.save(routingCase);

        handler.on(event(routingCase));

        assertThat(locked).containsExactly(routingCase.number());
        assertThat(redesignRequests).isEmpty();
    }

    @Test
    void 差し替えた経路版が再設計要の記録を持てば続けて再設計要を伝える() {
        RoutingCase routingCase = RoutingCaseFixture.redesignRequired(REDESIGN);
        repository.save(routingCase);

        handler.on(event(routingCase));

        assertThat(replacements).hasSize(1);
        assertThat(redesignRequests)
                .containsExactly(new RouteRedesignNotificationRequest("RC-2026-0001", 1, REDESIGN.requiredAt()));
    }

    @Test
    void 差し替え前の経路版が一致しないときは対象を見積りとして_再設計の追従を拒否された_を伝える() {
        RoutingCase routingCase = RoutingCaseFixture.confirmed().routingCase();
        repository.save(routingCase);
        replacementReceipt = new RouteReplacementReceipt.NotReplaced("PREVIOUS_VERSION_MISMATCH");
        RouteRedesignConfirmed event = event(routingCase);

        handler.on(event);

        assertThat(published)
                .singleElement()
                .isEqualTo(new RouteReassignmentRefused(
                        event.routingCaseId(),
                        event.caseNumber(),
                        1,
                        0,
                        "見積り",
                        "PREVIOUS_VERSION_MISMATCH",
                        event.quotationId(),
                        routingCase.shipperCompanyId(),
                        event.approvedBy()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"QUOTATION_NOT_FOUND", "NOT_REPLACEABLE", "RETIRED"})
    void 正常な理由は伝えない(String reason) {
        RoutingCase routingCase = RoutingCaseFixture.confirmed().routingCase();
        repository.save(routingCase);
        replacementReceipt = new RouteReplacementReceipt.NotReplaced(reason);

        handler.on(event(routingCase));

        assertThat(published).isEmpty();
    }

    @Test
    void 見積りが差し替えなかったときは再設計要を伝えない() {
        RoutingCase routingCase = RoutingCaseFixture.redesignRequired(REDESIGN);
        repository.save(routingCase);
        replacementReceipt = new RouteReplacementReceipt.NotReplaced("PREVIOUS_VERSION_MISMATCH");

        handler.on(event(routingCase));

        assertThat(redesignRequests).isEmpty();
    }
}
