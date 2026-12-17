package com.example.cargotracker.routing.application.internal.outboundservices.acl;

import com.example.cargotracker.booking.interfaces.api.RouteReassignment;
import com.example.cargotracker.booking.interfaces.api.RouteReassignmentReceipt;
import com.example.cargotracker.booking.interfaces.api.RouteReassignmentRequest;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Optional;
import java.util.UUID;

/**
 * 予約の公開 API（経路の割当て直し）を呼ぶ腐敗防止層（US-08 AC1。Bolt 84-2）。結果を経路設計の言葉（割り当てなかった理由）にして
 * 返す。予約の型（公開 API の引数と戻り値）は、この部品の外に出さない。
 */
public class BookingRouteReassignments {

    private final RouteReassignment routeReassignment;

    public BookingRouteReassignments(RouteReassignment routeReassignment) {
        this.routeReassignment = routeReassignment;
    }

    /**
     * 見積りの予約に、新しい経路版を割り当てる。
     *
     * @return 割り当てなかった理由（割り当てたか、すでに同じ経路版を指していたら空。予約がない見積りは「予約がない」を返す）
     */
    public Optional<String> reassign(
            UUID quotationId,
            String caseNumber,
            int previousRouteVersionNo,
            int routeVersionNo,
            UUID confirmedBy,
            UtcInstant confirmedAt,
            boolean amendmentTriggered) {
        RouteReassignmentReceipt receipt = routeReassignment.reassign(new RouteReassignmentRequest(
                quotationId,
                caseNumber,
                previousRouteVersionNo,
                routeVersionNo,
                confirmedBy,
                confirmedAt,
                amendmentTriggered));
        return switch (receipt) {
            case RouteReassignmentReceipt.Reassigned _, RouteReassignmentReceipt.AlreadyReassigned _ ->
                Optional.empty();
            case RouteReassignmentReceipt.NotReassigned(String reason) -> Optional.of(reason);
        };
    }
}
