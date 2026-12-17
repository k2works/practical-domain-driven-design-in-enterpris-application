package com.example.cargotracker.tracking.interfaces.web;

import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionApproval;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionApprovalRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 訂正を反映した場合の影響の文（BR-13 の「影響」。Bolt 74）。登録の確認と承認の画面が同じ所から作る。影響は承認と同じ判定を書かずに試して
 * 得る（{@link TrackingRecord#previewCorrection}）。
 */
final class CorrectionImpactViews {

    private CorrectionImpactViews() {}

    /** 反映した場合の影響。反映できなければ、承認できない理由の 1 行。 */
    static List<String> impact(TrackingRecord current, CorrectionApproval preview) {
        return switch (preview) {
            case CorrectionApproval.Rejected(CorrectionApprovalRejectionReason reason) -> List.of(rejection(reason));
            case CorrectionApproval.Approved approved -> changes(current, approved);
        };
    }

    private static List<String> changes(TrackingRecord current, CorrectionApproval.Approved approved) {
        TrackingRecord after = approved.trackingRecord();
        List<String> lines = new ArrayList<>();
        // 完了した追跡の訂正（US-13 AC6。Bolt 76）。完了を取り消す訂正は承認できないので、反映できる訂正は完了のまま
        if (current.completed()) {
            lines.add("この追跡は完了しています。反映しても、完了のままです。");
        }
        lines.add(change(
                "現在状態",
                TrackingRecordViews.status(current.currentStatus()),
                TrackingRecordViews.status(after.currentStatus())));
        lines.add(change(
                "最新の到着見込み",
                TrackingRecordViews.staff(current.latestEta()),
                TrackingRecordViews.staff(after.latestEta())));
        String underReview = after.milestones().stream()
                .filter(milestone -> milestone.state() == MilestoneState.UNDER_REVIEW)
                .map(Milestone::milestoneNo)
                .map(number -> "実績 " + number)
                .collect(Collectors.joining("、"));
        lines.add("確認中の実績: " + (underReview.isEmpty() ? "なし" : underReview));
        if (approved.pickupAdopted().isPresent()) {
            lines.add("予約の状態を輸送中に進めます。");
        }
        if (approved.deliveryConfirmed().isPresent()) {
            lines.add("予約の状態を輸送完了に進めます。");
        }
        if (approved.pickupAdopted().isEmpty() && approved.deliveryConfirmed().isEmpty()) {
            lines.add("予約の状態は変わりません。");
        }
        if (approved.placedUnderReview().isPresent()) {
            lines.add("荷主に、追跡が確認中になったお知らせを送ります。");
        }
        lines.add("荷主の追跡の照会は、採用の実績を訂正の後の値で示します。");
        return lines;
    }

    private static String change(String name, String before, String after) {
        return before.equals(after) ? name + ": " + before + " のまま" : name + ": " + before + " → " + after;
    }

    /** 承認できない理由の文。 */
    static String rejection(CorrectionApprovalRejectionReason reason) {
        return switch (reason) {
            case NOT_FOUND, NOT_PENDING -> "この訂正は承認待ちではありません。";
            case SELF_APPROVAL -> "別の追跡管理者の確認が必要です。あなたが登録した訂正は承認できません。";
            case BOOKING_CANCELLED -> "取消済みの予約の訂正は承認できません。";
            case REMOVES_PICKUP -> removes("集荷");
            case REMOVES_DELIVERY -> removes("引渡し");
        };
    }

    private static String removes(String kind) {
        return "反映すると採用の" + kind + "がなくなり、予約の状態を戻せないので承認できません。担当の営業担当者に連絡してください。";
    }
}
