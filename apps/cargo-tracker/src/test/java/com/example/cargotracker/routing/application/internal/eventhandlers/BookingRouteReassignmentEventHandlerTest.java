package com.example.cargotracker.routing.application.internal.eventhandlers;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.interfaces.api.RouteReassignmentReceipt;
import com.example.cargotracker.routing.acceptance.InMemoryRoutingCaseRepository;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.BookingRouteReassignments;
import com.example.cargotracker.routing.domain.events.RouteReassignmentRefused;
import com.example.cargotracker.routing.domain.events.RouteRedesignConfirmed;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseFixture;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * DE-34 を受けて予約へ新しい経路版を割り当てる listener。予約が受けなかった理由のうち、ずれが残るものは DE-36 で追跡へ伝え、有人案件にする
 * （W13 の H-3。Bolt 88。CP-88-1・CP-88-2）。正常な理由（予約がない・取消し済み・完了済み）では伝えない。
 */
class BookingRouteReassignmentEventHandlerTest {

    private final InMemoryRoutingCaseRepository repository = new InMemoryRoutingCaseRepository();
    private final List<Object> published = new ArrayList<>();
    private RouteReassignmentReceipt receipt = new RouteReassignmentReceipt.Reassigned();
    private final BookingRouteReassignmentEventHandler handler = new BookingRouteReassignmentEventHandler(
            new BookingRouteReassignments(request -> receipt), repository, published::add);

    private RouteRedesignConfirmed eventFor(RoutingCase routingCase) {
        repository.save(routingCase);
        return new RouteRedesignConfirmed(
                routingCase.id().value(),
                routingCase.number().text(),
                2,
                1,
                routingCase.quotationId(),
                UUID.randomUUID(),
                1,
                UUID.randomUUID(),
                new UtcInstant(Instant.parse("2026-10-07T05:00:00Z")),
                List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOOKING_UNDER_AMENDMENT", "PREVIOUS_VERSION_MISMATCH"})
    void ずれが残る理由は対象を予約として_再設計の追従を拒否された_を伝える(String reason) {
        RoutingCase routingCase = RoutingCaseFixture.confirmed().routingCase();
        receipt = new RouteReassignmentReceipt.NotReassigned(reason);
        RouteRedesignConfirmed event = eventFor(routingCase);

        handler.on(event);

        assertThat(published)
                .singleElement()
                .isEqualTo(new RouteReassignmentRefused(
                        event.routingCaseId(),
                        event.caseNumber(),
                        2,
                        1,
                        "予約",
                        reason,
                        event.quotationId(),
                        routingCase.shipperCompanyId(),
                        event.approvedBy()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"BOOKING_NOT_FOUND", "BOOKING_CANCELLED", "BOOKING_COMPLETED"})
    void 正常な理由は伝えない(String reason) {
        receipt = new RouteReassignmentReceipt.NotReassigned(reason);

        handler.on(eventFor(RoutingCaseFixture.confirmed().routingCase()));

        assertThat(published).isEmpty();
    }

    @Test
    void 割り当てた再配信では伝えない() {
        handler.on(eventFor(RoutingCaseFixture.confirmed().routingCase()));
        receipt = new RouteReassignmentReceipt.AlreadyReassigned();
        handler.on(eventFor(RoutingCaseFixture.confirmed().routingCase()));

        assertThat(published).isEmpty();
    }
}
