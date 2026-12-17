package com.example.cargotracker.booking.interfaces.api;

import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;
import java.util.UUID;

/**
 * 経路の割当て直しの依頼（予約の公開 API。Bolt 84-2）。業務キーは見積り ID と経路版（案件番号・経路版番号）。
 *
 * @param quotationId 見積り ID
 * @param routingCaseNumber 案件番号の表記
 * @param previousRouteVersionNo 差し替え前の経路版番号
 * @param routeVersionNo 新しい経路版番号
 * @param confirmedBy 新しい経路版を確定した経路設計者の利用者 ID
 * @param confirmedAt 新しい経路版を確定した時刻（承認 commit 時刻）
 * @param amendmentTriggered 予約の変更の承認による再設計の確定か（真なら、変更中の予約だけが受ける。D-199 の Q-2）
 */
public record RouteReassignmentRequest(
        UUID quotationId,
        String routingCaseNumber,
        int previousRouteVersionNo,
        int routeVersionNo,
        UUID confirmedBy,
        UtcInstant confirmedAt,
        boolean amendmentTriggered) {
    /** 予約の変更の承認によらない再設計の確定の依頼。 */
    public RouteReassignmentRequest(
            UUID quotationId,
            String routingCaseNumber,
            int previousRouteVersionNo,
            int routeVersionNo,
            UUID confirmedBy,
            UtcInstant confirmedAt) {
        this(quotationId, routingCaseNumber, previousRouteVersionNo, routeVersionNo, confirmedBy, confirmedAt, false);
    }

    public RouteReassignmentRequest {
        Objects.requireNonNull(quotationId, "quotationId");
        Objects.requireNonNull(routingCaseNumber, "routingCaseNumber");
        Objects.requireNonNull(confirmedBy, "confirmedBy");
        Objects.requireNonNull(confirmedAt, "confirmedAt");
    }
}
