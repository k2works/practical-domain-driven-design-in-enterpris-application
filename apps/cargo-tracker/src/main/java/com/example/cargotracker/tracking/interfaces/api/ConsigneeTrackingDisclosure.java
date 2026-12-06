package com.example.cargotracker.tracking.interfaces.api;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 荷受人に見せる追跡の項目（追跡の公開 API の照会の結果。US-19 AC2。BR-07。W14 の Bolt 91）。到着予定・現在状態・主要実績・最終更新時刻と、
 * 画面に示す追跡番号だけを持つ。料金・契約条件・書類・ほかの予約は持たない。状態と実績の名前は画面に示す日本語。
 *
 * @param trackingNumber 追跡番号
 * @param estimatedArrival 到着予定（最新の到着見込み）
 * @param currentStatus 現在状態の名前
 * @param milestones 主要実績（発生の古い順）
 * @param lastUpdatedAt 最終更新時刻。実績をまだ取得していなければ空
 */
public record ConsigneeTrackingDisclosure(
        String trackingNumber,
        Instant estimatedArrival,
        String currentStatus,
        List<Milestone> milestones,
        Optional<Instant> lastUpdatedAt) {

    public ConsigneeTrackingDisclosure {
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(estimatedArrival, "estimatedArrival");
        Objects.requireNonNull(currentStatus, "currentStatus");
        milestones = List.copyOf(milestones);
        Objects.requireNonNull(lastUpdatedAt, "lastUpdatedAt");
    }

    /**
     * 主要実績の 1 件。
     *
     * @param kind 実績の種類の名前
     * @param location 場所の UN/LOCODE
     * @param occurredAt 発生の時刻
     */
    public record Milestone(String kind, String location, Instant occurredAt) {
        public Milestone {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(location, "location");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }
}
