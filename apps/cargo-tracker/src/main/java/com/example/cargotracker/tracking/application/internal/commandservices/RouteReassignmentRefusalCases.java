package com.example.cargotracker.tracking.application.internal.commandservices;

import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServiceCaseDraft;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServiceCaseKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServicePriority;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;

/**
 * 再設計で確定した新しい経路版を、見積り・予約・追跡のどれかが受けなかった（ずれが残った）ときの有人案件の起票（W13 の H-3。Bolt 88）。
 * 追跡が自分で拒否したときと、経路設計が見積り・予約の拒否を DE-36 で伝えたときの、両方が使う。種類は再設計、優先度は高
 * （見積り・予約と追跡の経路版が食い違い、荷主に誤った予定を示しうる。CP-88-3）。
 *
 * <p>起票元キーは案件番号・経路版・対象・理由。DE-34・DE-36 の再配信で重複しない（CP-88-4）。起票できないとき（営業カレンダー未登録など）は、
 * 例外にして再配信させる（Bolt 85 の経路候補なしの起票と同じ）。組み立ては {@code TrackingConfiguration} が担う。
 */
public class RouteReassignmentRefusalCases {

    private static final String DEPARTMENT = "経路設計部";

    private static final String TARGET_BOOKING = "予約";
    private static final String TARGET_TRACKING = "追跡";

    private final SystemServiceCaseOpener opener;

    public RouteReassignmentRefusalCases(SystemServiceCaseOpener opener) {
        this.opener = opener;
    }

    /**
     * 有人案件を起票する。
     *
     * @param caseNumber 経路設計案件の番号（起票元キーにも使う。どの入口からも同じ値で来る）
     * @param routeVersionNo 反映できなかった経路版（再設計の確定では新しい版、変更の取りやめの戻しでは戻す先の版）
     * @param previousRouteVersionNo 反映できなかったため、対象が今も合意している経路版
     * @param target 反映できなかった対象（見積り・予約・追跡）
     * @param reason 拒否の理由（コード）
     * @param shipper 荷主企業
     * @param tracking 影響する追跡番号。あれば再設計の案件（予約か追跡番号が必須）、なければ荷主だけで起票できる見積り相談の案件にする
     * @param operator 起票者として記録する利用者（再設計を確定した経路設計者）
     * @param note 影響する追跡番号など、有人担当に知らせる補足（なければ空）
     */
    public void open(
            String caseNumber,
            int routeVersionNo,
            int previousRouteVersionNo,
            String target,
            String reason,
            CompanyId shipper,
            TrackingNumber tracking,
            UserId operator,
            String note) {
        String cause = "再設計のずれ: 経路設計案件 " + caseNumber + " の経路版 " + routeVersionNo + " を" + target + "に反映できなかった（"
                + reasonText(reason) + "。現在の経路版 " + previousRouteVersionNo + " のまま）"
                + note
                + "。有人担当が決めること: " + target + "を新しい経路版に合わせるか、再設計を見直すか";
        switch (opener.open(
                draftOf(cause, caseNumber, routeVersionNo, previousRouteVersionNo, shipper, tracking),
                operator,
                "ROUTE_REASSIGNMENT_REFUSED:" + caseNumber + ":" + routeVersionNo + ":" + originTarget(target) + ":"
                        + reason)) {
            case OpenServiceCaseOutcome.Opened _, OpenServiceCaseOutcome.Duplicate _ -> {
                // 起票した、または同じ案件がある
            }
            case OpenServiceCaseOutcome.CalendarNotRegistered _ ->
                throw new IllegalStateException("営業カレンダーが未登録のため、再設計のずれの有人案件を起票できない: " + caseNumber);
            case OpenServiceCaseOutcome.Incomplete incomplete ->
                throw new IllegalStateException("再設計のずれの有人案件の必須項目が足りない: " + incomplete.missing());
            case OpenServiceCaseOutcome.NotPermitted _ -> throw new IllegalStateException("システムの起票が権限で拒まれた（起こり得ない）");
        }
    }

    /**
     * 予約と追跡の拒否は同じ原因で重ねて起票しないよう、起票元のキーの対象を 1 つにする（D-199 の Q-3。Bolt 107-1）。変更の取りやめの戻しの対象名（「追跡（変更の取りやめ）」）も
     * 追跡と同じにする（F-9。Bolt 109-2）。見積りなどは別のまま。
     */
    private static String originTarget(String target) {
        return TARGET_BOOKING.equals(target) || target.startsWith(TARGET_TRACKING) ? "予約・追跡" : target;
    }

    private static ServiceCaseDraft draftOf(
            String cause,
            String caseNumber,
            int routeVersionNo,
            int previousRouteVersionNo,
            CompanyId shipper,
            TrackingNumber tracking) {
        if (tracking == null) {
            return ServiceCaseDraft.of(ServiceCaseKind.QUOTATION_CONSULTATION, ServicePriority.HIGH, cause, DEPARTMENT)
                    .withShipper(shipper);
        }
        return ServiceCaseDraft.of(ServiceCaseKind.REDESIGN, ServicePriority.HIGH, cause, DEPARTMENT)
                .withShipper(shipper)
                .withTracking(tracking)
                .withVersions(caseNumber + " 経路版 " + previousRouteVersionNo, caseNumber + " 経路版 " + routeVersionNo);
    }

    private static String reasonText(String reason) {
        return switch (reason) {
            case "PREVIOUS_VERSION_MISMATCH" -> "差し替え前の経路版が現在の経路版と一致しない";
            case "EXECUTED_LEG_CHANGED" -> "実行済みの区間が新しい経路版で変わる";
            case "BOOKING_UNDER_AMENDMENT" -> "予約が変更中";
            case "AMENDMENT_NOT_PENDING" -> "予約の変更を取りやめた後に、取りやめた変更の再設計の確定が届いた";
            case "AMENDMENT_REDESIGN_VERSION_MISMATCH" -> "案件の最新の経路版が、予約が合意している経路版と違う（変更の取りやめの後など）";
            case "TARGET_LEGS_UNAVAILABLE" -> "戻す先の経路版の区間を経路設計から取れない、または予定の規則に合わない";
            default -> reason;
        };
    }
}
