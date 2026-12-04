package com.example.cargotracker.quotation.domain.model.aggregates;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.quotation.domain.events.QuotationRouteReplaced;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRoute;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRouteLeg;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.RouteReplacementResult;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 割り当てた経路版の差し替え（US-08 AC1。Bolt 84-1）。再設計で確定した新しい経路版（案件 RC-2026-0001 の経路版 2）に、割り当て済みの
 * 経路版 1 から差し替える。状態の組み合わせの 1 本（T-163）。
 */
class QuotationRouteReplacementTest {

    private static final String CASE = "RC-2026-0001";
    private static final UtcInstant REPLACED_AT = at("2026-10-12T00:00:00Z");

    private final QuotationId id = new QuotationId(UUID.randomUUID());
    private final TransportRequestId transportRequestId = new TransportRequestId(UUID.randomUUID());
    private final UserId salesRep = new UserId(UUID.randomUUID());
    private final UserId shipperUser = new UserId(UUID.randomUUID());

    @Test
    void 荷主承認待ちは前の版と一致すれば新しい経路版に差し替わり印が外れイベントが残る() {
        Quotation quotation = awaitingApproval();
        quotation.markRouteRedesignRequired(CASE, 1, at("2026-10-08T06:00:00Z"));

        RouteReplacementResult result = quotation.replaceRoute(route(2, "V-303"), 1, REPLACED_AT);

        assertThat(result).isEqualTo(RouteReplacementResult.REPLACED);
        assertThat(quotation.status()).isEqualTo(QuotationStatus.AWAITING_SHIPPER_APPROVAL);
        assertThat(quotation.assignedRoute()).hasValueSatisfying(route -> {
            assertThat(route.routeVersionNo()).isEqualTo(2);
            assertThat(route.redesignRequired()).isFalse();
            assertThat(route.legs()).extracting(AssignedRouteLeg::voyageNumber).containsExactly("V-303");
        });
        assertThat(quotation.domainEvents())
                .singleElement()
                .isInstanceOfSatisfying(QuotationRouteReplaced.class, event -> {
                    assertThat(event.routeVersionNo()).isEqualTo(2);
                    assertThat(event.previousRouteVersionNo()).isEqualTo(1);
                    assertThat(event.approvalRevoked()).isFalse();
                    assertThat(event.replacedAt()).isEqualTo(REPLACED_AT);
                });
    }

    @Test
    void 承認済みは承認を取り消して荷主承認待ちに戻り新しい経路で承認し直せる() {
        Quotation quotation = awaitingApproval();
        quotation.approveByShipper(shipperUser, at("2026-10-07T06:00:00Z"));
        quotation.clearDomainEvents();

        RouteReplacementResult result = quotation.replaceRoute(route(2, "V-303"), 1, REPLACED_AT);

        assertThat(result).isEqualTo(RouteReplacementResult.REPLACED);
        assertThat(quotation.status()).isEqualTo(QuotationStatus.AWAITING_SHIPPER_APPROVAL);
        assertThat(quotation.shipperApproval()).isEmpty();
        assertThat(quotation.domainEvents())
                .singleElement()
                .isInstanceOfSatisfying(
                        QuotationRouteReplaced.class,
                        event -> assertThat(event.approvalRevoked()).isTrue());
        quotation.clearDomainEvents();
        assertThat(quotation.approveByShipper(shipperUser, at("2026-10-12T01:00:00Z")))
                .isEmpty();
        assertThat(quotation.status()).isEqualTo(QuotationStatus.APPROVED);
    }

    @Test
    void 予約確定済みの差し替えは荷主の承認と承認済みの状態を残して経路だけ置き換えイベントを残さない() {
        Quotation quotation = awaitingApproval();
        quotation.approveByShipper(shipperUser, at("2026-10-07T06:00:00Z"));
        quotation.clearDomainEvents();

        RouteReplacementResult result = quotation.replaceBookedRoute(route(2, "V-303"), 1);

        assertThat(result).isEqualTo(RouteReplacementResult.REPLACED);
        assertThat(quotation.status()).isEqualTo(QuotationStatus.APPROVED);
        assertThat(quotation.shipperApproval()).isPresent();
        assertThat(quotation.assignedRoute().orElseThrow().routeVersionNo()).isEqualTo(2);
        assertThat(quotation.domainEvents()).isEmpty();
        assertThat(quotation.replaceBookedRoute(route(2, "V-303"), 1))
                .isEqualTo(RouteReplacementResult.ALREADY_REPLACED);
        assertThat(quotation.replaceBookedRoute(route(4, "V-303"), 3))
                .isEqualTo(RouteReplacementResult.PREVIOUS_VERSION_MISMATCH);
    }

    @Test
    void 承認済みでない見積りの予約確定済みの差し替えは行わない() {
        assertThat(awaitingApproval().replaceBookedRoute(route(2, "V-303"), 1))
                .isEqualTo(RouteReplacementResult.NOT_REPLACEABLE);
    }

    @Test
    void 同じ新しい経路版の差し替えの再配信は何もしない() {
        Quotation quotation = awaitingApproval();
        quotation.replaceRoute(route(2, "V-303"), 1, REPLACED_AT);
        quotation.clearDomainEvents();

        RouteReplacementResult result = quotation.replaceRoute(route(2, "V-303"), 1, REPLACED_AT);

        assertThat(result).isEqualTo(RouteReplacementResult.ALREADY_REPLACED);
        assertThat(quotation.domainEvents()).isEmpty();
    }

    @Test
    void 割り当て済みの経路版が前の版と一致しなければ差し替えない() {
        Quotation quotation = awaitingApproval();

        RouteReplacementResult result = quotation.replaceRoute(route(3, "V-303"), 2, REPLACED_AT);

        assertThat(result).isEqualTo(RouteReplacementResult.PREVIOUS_VERSION_MISMATCH);
        assertThat(quotation.assignedRoute().orElseThrow().routeVersionNo()).isEqualTo(1);
        assertThat(quotation.domainEvents()).isEmpty();
    }

    @Test
    void 経路を割り当てていない見積りには差し替えない() {
        Quotation quotation = routingRequested();

        assertThat(quotation.replaceRoute(route(2, "V-303"), 1, REPLACED_AT))
                .isEqualTo(RouteReplacementResult.NOT_REPLACEABLE);
        assertThat(quotation.assignedRoute()).isEmpty();
    }

    @Test
    void 置換済み_失効_無効の見積りには差し替えない() {
        Quotation quotation = awaitingApproval();
        quotation.voidByTermsRevision();
        quotation.clearDomainEvents();

        assertThat(quotation.replaceRoute(route(2, "V-303"), 1, REPLACED_AT)).isEqualTo(RouteReplacementResult.RETIRED);
        assertThat(quotation.assignedRoute().orElseThrow().routeVersionNo()).isEqualTo(1);
    }

    @Test
    void 差し替えた経路は実行済みの先頭の区間を飛ばして最初の未実行の区間で出発済みを判定する() {
        Quotation quotation = awaitingApproval();
        AssignedRoute replaced = new AssignedRoute(
                CASE,
                2,
                REPLACED_AT,
                List.of(
                        new AssignedRouteLeg(
                                "V-201",
                                new Location("JPTYO"),
                                new Location("SGSIN"),
                                at("2026-10-10T00:00:00Z"),
                                at("2026-10-11T00:00:00Z")),
                        new AssignedRouteLeg(
                                "V-303",
                                new Location("SGSIN"),
                                new Location("NLRTM"),
                                at("2099-10-12T03:00:00Z"),
                                at("2099-10-30T09:00:00Z"))));
        quotation.replaceRoute(replaced, 1, REPLACED_AT);

        assertThat(quotation.isRouteDepartedAt(at("2026-10-12T01:00:00Z"))).isFalse();
        assertThat(quotation.approvalRejectionAt(at("2026-10-12T01:00:00Z"))).isEmpty();
        assertThat(quotation.isRouteDepartedAt(at("2099-10-12T03:00:00Z"))).isTrue();
    }

    @Test
    void 差し替えた経路の区間がすべて実行済みなら出発済み() {
        Quotation quotation = awaitingApproval();
        AssignedRoute allExecuted = new AssignedRoute(
                CASE,
                2,
                REPLACED_AT,
                List.of(new AssignedRouteLeg(
                        "V-201",
                        new Location("JPTYO"),
                        new Location("SGSIN"),
                        at("2026-10-10T00:00:00Z"),
                        at("2026-10-11T00:00:00Z"))));
        quotation.replaceRoute(allExecuted, 1, REPLACED_AT);

        assertThat(quotation.isRouteDepartedAt(at("2026-10-12T01:00:00Z"))).isTrue();
    }

    private static AssignedRoute route(int routeVersionNo, String voyageNumber) {
        return new AssignedRoute(
                CASE,
                routeVersionNo,
                at("2026-10-08T02:00:00Z"),
                List.of(new AssignedRouteLeg(
                        voyageNumber,
                        new Location("JPTYO"),
                        new Location("NLRTM"),
                        at("2099-10-12T03:00:00Z"),
                        at("2099-10-30T09:00:00Z"))));
    }

    private Quotation routingRequested() {
        Quotation quotation = Quotation.create(id, transportRequestId, 1, 1);
        quotation.calculate(QuotationFixture.completeInput(), at("2026-10-05T04:00:00Z"));
        quotation.presentInternally(salesRep, at("2026-10-05T04:30:00Z"));
        quotation.requestRouteDesign(shipperUser, at("2026-10-06T02:00:00Z"));
        quotation.clearDomainEvents();
        return quotation;
    }

    private Quotation awaitingApproval() {
        Quotation quotation = routingRequested();
        quotation.assignRoute(route(1, "V-201"), at("2026-10-08T02:30:00Z"));
        quotation.clearDomainEvents();
        return quotation;
    }

    private static UtcInstant at(String instant) {
        return new UtcInstant(Instant.parse(instant));
    }
}
