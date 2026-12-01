package com.example.cargotracker.tracking.infrastructure.persistence;

import java.time.OffsetDateTime;

/**
 * 追跡一覧（S-11）の 1 行。追跡記録の表（`tracking_record`）の、一覧に要る列だけ（Bolt 26）。当初の到着予定は表では NULL 可。
 *
 * @param trackingNumber 追跡番号
 * @param currentStatus 現在状態
 * @param originalEta 当初の到着予定
 * @param latestEta 最新の到着見込み（Bolt 27）
 * @param lastAcquiredAt 最終取得時刻（NULL 可。Bolt 39g3）
 * @param nextExpectedAt 次の予定の実績の予定時刻（NULL 可。Bolt 39g4）
 * @param createdAt 作成時刻（追跡の開始時刻）
 * @param bookingStatus 追跡の予約状態（Bolt 66-1）
 * @param correctionPending 訂正の承認待ちがあるか（Bolt 74）
 */
public record TrackingRecordSummaryRow(
        String trackingNumber,
        String currentStatus,
        OffsetDateTime originalEta,
        OffsetDateTime latestEta,
        OffsetDateTime lastAcquiredAt,
        OffsetDateTime nextExpectedAt,
        OffsetDateTime createdAt,
        String bookingStatus,
        boolean correctionPending) {}
