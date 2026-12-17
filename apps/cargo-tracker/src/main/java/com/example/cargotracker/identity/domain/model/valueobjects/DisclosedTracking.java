package com.example.cargotracker.identity.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 開示した追跡。参照許可を受諾した荷受人に示す、追跡の 4 つの項目と追跡番号（追跡の公開 API から写した値。US-19 AC2。W14 の Bolt 91）。
 * {@link DisclosureScope#STANDARD} の範囲だけを持つ。
 *
 * @param trackingNumber 追跡番号
 * @param estimatedArrival 到着予定
 * @param currentStatus 現在状態の名前
 * @param milestones 主要実績（発生の古い順）
 * @param lastUpdatedAt 最終更新時刻。実績をまだ取得していなければ空
 * @param underReview 確認中か（確認中の実績の中身は持たない。US-10 AC5。W14 の Bolt 93）
 * @param freshnessExceeded 鮮度超過か（US-10 AC5）
 * @param nextUpdateAt 次回の更新の目安。なければ空
 */
@ValueObject
public record DisclosedTracking(
        String trackingNumber,
        Instant estimatedArrival,
        String currentStatus,
        List<DisclosedMilestone> milestones,
        Optional<Instant> lastUpdatedAt,
        boolean underReview,
        boolean freshnessExceeded,
        Optional<Instant> nextUpdateAt) {

    public DisclosedTracking {
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(estimatedArrival, "estimatedArrival");
        Objects.requireNonNull(currentStatus, "currentStatus");
        milestones = List.copyOf(milestones);
        Objects.requireNonNull(lastUpdatedAt, "lastUpdatedAt");
        Objects.requireNonNull(nextUpdateAt, "nextUpdateAt");
    }

    /**
     * 開示した主要実績の 1 件。
     *
     * @param kind 実績の種類の名前
     * @param location 場所の UN/LOCODE
     * @param occurredAt 発生の時刻
     */
    public record DisclosedMilestone(String kind, String location, Instant occurredAt) {
        public DisclosedMilestone {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(location, "location");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }
}
