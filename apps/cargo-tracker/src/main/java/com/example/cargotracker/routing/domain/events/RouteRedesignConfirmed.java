package com.example.cargotracker.routing.domain.events;

import com.example.cargotracker.shared.annotation.ddd.DomainEvent;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.List;
import java.util.UUID;

/**
 * DE-34 再設計で新しい経路版を確定した（US-08 AC1。Bolt 84-1）。再設計の版の確定で前の版（再設計要）を旧版にしたことを伝える。
 * DE-05（初回の確定）とは別にして、初回の割当てと差し替えを区別する。見積り（割り当てた経路版を前の版から差し替える）を、
 * 経路設計の中の listener が見積りの公開 API で呼ぶ。業務キーは経路設計案件 ID と経路版番号。イベントはドメインの型を持たない。
 *
 * @param routingCaseId 経路設計案件 ID
 * @param caseNumber 案件番号（表示用の文字列）
 * @param routeVersionNo 確定した新しい経路版番号
 * @param previousRouteVersionNo 旧版にした前の経路版番号
 * @param quotationId 依頼元の見積り ID
 * @param transportRequestId 輸送要求 ID
 * @param transportRequestVersionNo 輸送要求の版番号
 * @param approvedBy 承認者（経路設計者）の利用者 ID
 * @param approvedAt 承認 commit 時刻
 * @param referencedInfoVersions 参照情報版（確定した候補の区間の航海の採用情報版。区間の順）
 * @param amendmentTriggered 予約の変更の承認による再設計の確定か（前の経路版の再設計の理由が「変更の承認による再設計」。予約は変更中のときだけ受ける。D-199 の Q-2）
 */
@DomainEvent
public record RouteRedesignConfirmed(
        UUID routingCaseId,
        String caseNumber,
        int routeVersionNo,
        int previousRouteVersionNo,
        UUID quotationId,
        UUID transportRequestId,
        int transportRequestVersionNo,
        UUID approvedBy,
        UtcInstant approvedAt,
        List<String> referencedInfoVersions,
        boolean amendmentTriggered) {
    /** 予約の変更の承認による再設計でない確定（再設計の理由が評価・手作業の再設計）。 */
    public RouteRedesignConfirmed(
            UUID routingCaseId,
            String caseNumber,
            int routeVersionNo,
            int previousRouteVersionNo,
            UUID quotationId,
            UUID transportRequestId,
            int transportRequestVersionNo,
            UUID approvedBy,
            UtcInstant approvedAt,
            List<String> referencedInfoVersions) {
        this(
                routingCaseId,
                caseNumber,
                routeVersionNo,
                previousRouteVersionNo,
                quotationId,
                transportRequestId,
                transportRequestVersionNo,
                approvedBy,
                approvedAt,
                referencedInfoVersions,
                false);
    }

    public RouteRedesignConfirmed {
        referencedInfoVersions = List.copyOf(referencedInfoVersions);
    }
}
