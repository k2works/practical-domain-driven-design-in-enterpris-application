package com.example.cargotracker.quotation.interfaces.api.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.quotation.acceptance.InMemoryQuotationRepository;
import com.example.cargotracker.quotation.acceptance.InMemoryTransportRequestRepository;
import com.example.cargotracker.quotation.application.internal.commandservices.RouteReplacementService;
import com.example.cargotracker.quotation.domain.events.QuotationRouteReplaced;
import com.example.cargotracker.quotation.domain.model.aggregates.Quotation;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRoute;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRouteLeg;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.interfaces.api.RouteAssignmentLeg;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacementReceipt;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacementRequest;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 見積りの公開 API の経路の差し替え（US-08 AC1。Bolt 84-1）。 */
class RouteReplacementAdapterTest {

    private static final Instant NOW = Instant.parse("2026-10-12T00:00:01Z");
    private static final UserId STAFF = new UserId(UUID.randomUUID());
    private static final String CASE = "RC-2026-0001";

    private final InMemoryQuotationRepository quotations = new InMemoryQuotationRepository();
    private final InMemoryTransportRequestRepository transportRequests = new InMemoryTransportRequestRepository();
    private final List<Object> published = new ArrayList<>();
    private final RouteReplacementAdapter adapter = new RouteReplacementAdapter(new RouteReplacementService(
            quotations, transportRequests, published::add, Clock.fixed(NOW, ZoneOffset.UTC)));

    @Test
    void 割り当て済みの経路版を新しい経路版に差し替えてDE35を発行しもう一度は何もしない() {
        Quotation quotation = awaitingApproval(UUID.randomUUID());

        assertThat(adapter.reassign(request(quotation.id().value(), 1, 2, legs())))
                .isEqualTo(new RouteReplacementReceipt.Replaced());
        assertThat(adapter.reassign(request(quotation.id().value(), 1, 2, legs())))
                .isEqualTo(new RouteReplacementReceipt.AlreadyReplaced());

        assertThat(quotations.findById(quotation.id()).orElseThrow().assignedRoute())
                .hasValueSatisfying(route -> assertThat(route.routeVersionNo()).isEqualTo(2));
        assertThat(published).singleElement().isInstanceOf(QuotationRouteReplaced.class);
    }

    @Test
    void 差し替えなかった理由を公開APIの理由の名前で返す() {
        Quotation quotation = awaitingApproval(UUID.randomUUID());

        assertThat(adapter.reassign(request(UUID.randomUUID(), 1, 2, legs())))
                .isEqualTo(new RouteReplacementReceipt.NotReplaced(
                        RouteReplacementReceipt.NotReplaced.QUOTATION_NOT_FOUND));
        assertThat(adapter.reassign(request(quotation.id().value(), 2, 3, legs())))
                .isEqualTo(new RouteReplacementReceipt.NotReplaced(
                        RouteReplacementReceipt.NotReplaced.PREVIOUS_VERSION_MISMATCH));
        assertThat(published).isEmpty();
    }

    @Test
    void 輸送要求の予約が確定していれば荷主の承認と状態を残して経路版だけ差し替えDE35は出さない() {
        TransportRequestId transportRequestId = bookedTransportRequest();
        Quotation quotation = awaitingApproval(transportRequestId.value());
        Quotation approved = quotations.findById(quotation.id()).orElseThrow();
        approved.approveByShipper(STAFF, new UtcInstant(Instant.parse("2026-10-07T06:00:00Z")));
        quotations.update(approved);

        assertThat(adapter.reassign(request(quotation.id().value(), 1, 2, legs())))
                .isEqualTo(new RouteReplacementReceipt.Replaced());

        Quotation after = quotations.findById(quotation.id()).orElseThrow();
        assertThat(after.status()).isEqualTo(QuotationStatus.APPROVED);
        assertThat(after.shipperApproval()).isPresent();
        assertThat(after.assignedRoute())
                .hasValueSatisfying(route -> assertThat(route.routeVersionNo()).isEqualTo(2));
        assertThat(published).isEmpty();
    }

    @Test
    void 区間のない依頼は例外にせず不正な依頼として返す() {
        Quotation quotation = awaitingApproval(UUID.randomUUID());

        assertThat(adapter.reassign(request(quotation.id().value(), 1, 2, List.of())))
                .isEqualTo(
                        new RouteReplacementReceipt.NotReplaced(RouteReplacementReceipt.NotReplaced.INVALID_REQUEST));
        assertThat(quotations.findById(quotation.id()).orElseThrow().status())
                .isEqualTo(QuotationStatus.AWAITING_SHIPPER_APPROVAL);
    }

    private TransportRequestId bookedTransportRequest() {
        TransportRequest submitted = TransportRequest.submit(
                new TransportRequestId(UUID.randomUUID()),
                new TransportRequestNumber(2026, 1),
                new CompanyId(UUID.randomUUID()),
                ShipmentTermsFixture.generalCargo(),
                STAFF,
                new UtcInstant(Instant.parse("2026-10-05T00:00:00Z")));
        transportRequests.save(submitted);
        TransportRequest found = transportRequests.findById(submitted.id()).orElseThrow();
        found.approve(1, STAFF, "根拠", new UtcInstant(Instant.parse("2026-10-05T01:00:00Z")));
        found.markQuotationPresented(1);
        found.markRoutingRequested(1);
        found.markAwaitingApproval(1);
        found.markReadyToBook(1);
        found.markBooked(1);
        transportRequests.update(found);
        return found.id();
    }

    private Quotation awaitingApproval(UUID transportRequestId) {
        Quotation quotation =
                Quotation.create(new QuotationId(UUID.randomUUID()), new TransportRequestId(transportRequestId), 1, 1);
        quotation.calculate(QuotationFixture.completeInput(), new UtcInstant(Instant.parse("2026-10-05T04:00:00Z")));
        quotation.presentInternally(STAFF, new UtcInstant(Instant.parse("2026-10-05T04:30:00Z")));
        quotation.requestRouteDesign(STAFF, new UtcInstant(Instant.parse("2026-10-06T02:00:00Z")));
        quotation.assignRoute(
                new AssignedRoute(
                        CASE,
                        1,
                        new UtcInstant(Instant.parse("2026-10-07T05:00:00Z")),
                        List.of(new AssignedRouteLeg(
                                "V-201",
                                new Location("JPTYO"),
                                new Location("NLRTM"),
                                new UtcInstant(Instant.parse("2099-10-12T00:00:00Z")),
                                new UtcInstant(Instant.parse("2099-10-30T09:00:00Z"))))),
                new UtcInstant(Instant.parse("2026-10-07T05:01:00Z")));
        quotation.clearDomainEvents();
        quotations.save(quotation);
        return quotation;
    }

    private static RouteReplacementRequest request(
            UUID quotationId, int previousRouteVersionNo, int routeVersionNo, List<RouteAssignmentLeg> legs) {
        return new RouteReplacementRequest(
                quotationId,
                CASE,
                previousRouteVersionNo,
                routeVersionNo,
                new UtcInstant(Instant.parse("2026-10-12T00:00:00Z")),
                legs);
    }

    private static List<RouteAssignmentLeg> legs() {
        return List.of(new RouteAssignmentLeg(
                "V-303",
                new Location("JPTYO"),
                new Location("NLRTM"),
                new UtcInstant(Instant.parse("2099-10-12T00:00:00Z")),
                new UtcInstant(Instant.parse("2099-10-30T09:00:00Z"))));
    }
}
