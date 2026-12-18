package com.example.cargotracker.tracking.application.internal.queryservices;

import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingStatus;
import java.util.EnumMap;
import java.util.Map;

/**
 * 画面と公開 API（荷受人に見せる追跡の項目）が共に使う追跡の表示名（Bolt 110-4。W14 の J-3。公開 API の実装が画面に依存しないように、画面の
 * 表示の値から移した）。表にない値は例外にし、すべての値に表示名があることを画面の単体テストで確かめる（値を足したときの抜けを拾う。Bolt 26
 * レビュー P-1）。
 */
public final class TrackingDisplayNames {

    /**
     * 追跡状態の表示名（ドメインモデルの追跡状態の候補の名前。業務責任者の確認前。Bolt 26 計画の確認ポイント 6）。荷主の照会（US-09）も
     * 同じ名前を使う。10 個の値を表に置く（switch では循環的複雑度の上限を超えるため）。
     */
    private static final Map<TrackingStatus, String> STATUS_NAMES = new EnumMap<>(Map.of(
            TrackingStatus.BOOKED, "予約確定",
            TrackingStatus.PICKUP_SCHEDULED, "集荷予定",
            TrackingStatus.PICKED_UP, "集荷済み",
            TrackingStatus.RECEIVED_AT_ORIGIN, "出発地搬入済み",
            TrackingStatus.IN_TRANSIT, "輸送中",
            TrackingStatus.TRANSSHIPPING, "積替え中",
            TrackingStatus.ARRIVED_AT_DESTINATION, "目的地到着",
            TrackingStatus.READY_FOR_DELIVERY, "引渡し可能",
            TrackingStatus.DELIVERED, "引渡し済み",
            TrackingStatus.UNDER_REVIEW, "確認中"));

    /** 実績の種類の表示名（用語集の実績の種類。Bolt 26c）。 */
    private static final Map<MilestoneKind, String> KIND_NAMES = new EnumMap<>(Map.of(
            MilestoneKind.PICKUP, "集荷",
            MilestoneKind.RECEIPT_AT_ORIGIN, "搬入",
            MilestoneKind.DEPARTURE, "出発",
            MilestoneKind.TRANSSHIPMENT, "積替",
            MilestoneKind.ARRIVAL, "到着",
            MilestoneKind.DELIVERY, "引渡し"));

    private TrackingDisplayNames() {}

    /** 追跡状態の表示名。 */
    public static String status(TrackingStatus status) {
        return name(STATUS_NAMES, status, "追跡状態");
    }

    /** 実績の種類の表示名。 */
    public static String kind(MilestoneKind kind) {
        return name(KIND_NAMES, kind, "実績の種類");
    }

    private static <E extends Enum<E>> String name(Map<E, String> names, E value, String what) {
        String name = names.get(value);
        if (name == null) {
            throw new IllegalStateException(what + "の表示名がありません: " + value);
        }
        return name;
    }
}
