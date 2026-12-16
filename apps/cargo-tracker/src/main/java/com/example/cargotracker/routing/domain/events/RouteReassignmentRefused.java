package com.example.cargotracker.routing.domain.events;

import com.example.cargotracker.shared.annotation.ddd.DomainEvent;
import com.example.cargotracker.shared.domain.CompanyId;
import java.util.Set;
import java.util.UUID;

/**
 * DE-36 再設計で確定した新しい経路版を、見積りか予約が受けなかった（ずれが残った）。見積り・予約へ割り当てる経路設計の listener が、
 * ずれの原因になる理由（{@link #requiresAttention(String)}）のときだけ出す。追跡が受けて、有人案件を起票する（W13 の H-3。Bolt 88）。
 *
 * @param routingCaseId 経路設計案件の ID
 * @param caseNumber 経路設計案件の番号
 * @param routeVersionNo 反映できなかった新しい経路版
 * @param previousRouteVersionNo 差し替え前として伝えた経路版
 * @param target 反映できなかった対象（{@link #TARGET_QUOTATION}・{@link #TARGET_BOOKING}）
 * @param reason 受けなかった理由のコード
 * @param quotationId 依頼元の見積り ID
 * @param shipperCompanyId 荷主企業
 * @param operatorUserId 再設計を確定した経路設計者（有人案件の起票者に記録する）
 */
@DomainEvent
public record RouteReassignmentRefused(
        UUID routingCaseId,
        String caseNumber,
        int routeVersionNo,
        int previousRouteVersionNo,
        String target,
        String reason,
        UUID quotationId,
        CompanyId shipperCompanyId,
        UUID operatorUserId) {

    public static final String TARGET_QUOTATION = "見積り";
    public static final String TARGET_BOOKING = "予約";
    /** 予約の変更の承認による再設計の依頼（DE-37）を、案件の最新の経路版が合わず受けられなかった（D-199 の Q-1）。 */
    public static final String TARGET_AMENDMENT_REDESIGN = "再設計の依頼";

    public static final String REASON_AMENDMENT_REDESIGN_VERSION_MISMATCH = "AMENDMENT_REDESIGN_VERSION_MISMATCH";

    /** 経路版の不一致と、変更中の予約。予約なし・取消し済み・完了済み・見積りの置換済みや失効は、正常なので伝えない。 */
    private static final Set<String> REQUIRES_ATTENTION = Set.of(
            "PREVIOUS_VERSION_MISMATCH",
            "BOOKING_UNDER_AMENDMENT",
            "AMENDMENT_NOT_PENDING",
            REASON_AMENDMENT_REDESIGN_VERSION_MISMATCH);

    /** ずれが残り人の対応が要る理由か（CP-88-1）。 */
    public static boolean requiresAttention(String reason) {
        return REQUIRES_ATTENTION.contains(reason);
    }
}
