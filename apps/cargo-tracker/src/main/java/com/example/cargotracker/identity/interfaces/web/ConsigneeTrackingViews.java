package com.example.cargotracker.identity.interfaces.web;

import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.platform.web.DateTimeDisplay;
import java.time.Instant;
import java.util.List;

/**
 * 荷受人に示す追跡の表示の値（C-11 の照会と C-12 の受諾後の詳細で共通。US-10、US-19 AC2。W14 の Bolt 93）。開示範囲の 4 項目と追跡番号、
 * 確認中・鮮度超過の案内の出し分けを、画面の部品（{@code identity/consignee/tracking-items}）へ渡す文字列にする。
 */
final class ConsigneeTrackingViews {

    private static final String NONE = "-";

    private ConsigneeTrackingViews() {}

    /**
     * 担当窓口の文（日本語と英語。確認中・鮮度超過の案内）。受付時間は問い合わせと同じ（台帳 D-29・D-164。レイアウトの案内と同じ）。
     */
    static String contactHours() {
        String zone = DateTimeDisplay.customerZoneLabel(Instant.now());
        return "荷主、またはカスタマーサポート（平日 09:00〜18:00 " + zone + "） / The shipper, or customer support (weekdays 09:00-18:00 "
                + zone + ")";
    }

    static TrackingView view(DisclosedTracking disclosed) {
        List<String> milestones = disclosed.milestones().stream()
                .map(m -> m.kind() + " " + m.location() + " " + DateTimeDisplay.customer(m.occurredAt()))
                .toList();
        return new TrackingView(
                disclosed.trackingNumber(),
                DateTimeDisplay.customer(disclosed.estimatedArrival()),
                disclosed.currentStatus(),
                disclosed.lastUpdatedAt().map(DateTimeDisplay::customer).orElse(NONE),
                milestones,
                disclosed.underReview(),
                disclosed.freshnessExceeded(),
                disclosed.nextUpdateAt().map(DateTimeDisplay::customer).orElse(NONE));
    }

    /**
     * 荷受人に示す追跡の項目。
     *
     * @param trackingNumber 追跡番号
     * @param estimatedArrival 到着予定
     * @param currentStatus 現在状態
     * @param lastUpdatedAt 最終更新時刻（なければ {@code -}）
     * @param milestones 主要実績
     * @param underReview 確認中の案内を示すか
     * @param freshnessExceeded 鮮度超過の案内を示すか
     * @param nextUpdate 次回の更新（なければ {@code -}）
     */
    record TrackingView(
            String trackingNumber,
            String estimatedArrival,
            String currentStatus,
            String lastUpdatedAt,
            List<String> milestones,
            boolean underReview,
            boolean freshnessExceeded,
            String nextUpdate) {
        TrackingView {
            milestones = List.copyOf(milestones);
        }
    }
}
