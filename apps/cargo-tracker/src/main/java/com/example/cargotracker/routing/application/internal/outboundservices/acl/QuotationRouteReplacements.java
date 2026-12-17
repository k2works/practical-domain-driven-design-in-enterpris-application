package com.example.cargotracker.routing.application.internal.outboundservices.acl;

import com.example.cargotracker.quotation.interfaces.api.RouteAssignmentLeg;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacement;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacementReceipt;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacementRequest;
import com.example.cargotracker.routing.domain.model.valueobjects.Leg;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 見積りの公開 API（経路の差し替え）を呼ぶ腐敗防止層（US-08 AC1。Bolt 84-1）。経路設計の区間を公開 API の形に変え、結果を
 * 経路設計の言葉（差し替えなかった理由）にして返す。見積りの型（公開 API の引数と戻り値）は、この部品の外に出さない。
 */
public class QuotationRouteReplacements {

    private final RouteReplacement routeReplacement;

    public QuotationRouteReplacements(RouteReplacement routeReplacement) {
        this.routeReplacement = routeReplacement;
    }

    /**
     * 依頼元の見積りに割り当てた経路版を、新しい経路版に差し替える。
     *
     * @return 差し替えなかった理由（差し替えたか、すでに同じ経路版に差し替えていたら空）
     */
    public Optional<String> reassign(
            UUID quotationId,
            RoutingCaseNumber number,
            int previousRouteVersionNo,
            int routeVersionNo,
            UtcInstant confirmedAt,
            List<Leg> legs) {
        RouteReplacementReceipt receipt = routeReplacement.reassign(new RouteReplacementRequest(
                quotationId,
                number.text(),
                previousRouteVersionNo,
                routeVersionNo,
                confirmedAt,
                legs.stream()
                        .map(leg -> new RouteAssignmentLeg(
                                leg.voyageNumber(), leg.load(), leg.discharge(), leg.departureAt(), leg.arrivalAt()))
                        .toList()));
        return switch (receipt) {
            case RouteReplacementReceipt.Replaced _, RouteReplacementReceipt.AlreadyReplaced _ -> Optional.empty();
            case RouteReplacementReceipt.NotReplaced(String reason) -> Optional.of(reason);
        };
    }
}
