package com.example.cargotracker.booking.interfaces.api;

/** 取消しの反映の結果（予約の公開 API。ADR-024。Bolt 65）。 */
public sealed interface CargoCancellationReceipt {

    /** 追跡の予約状態を取消済みにした（すでに取消済みも含む）。 */
    record Cancelled() implements CargoCancellationReceipt {}

    /** 採用済みか確認中の実績があるので、取り消さなかった。 */
    record CargoMoved() implements CargoCancellationReceipt {}

    /** その予約の追跡の記録がない（追跡の開始の前）。 */
    record TrackingNotStarted() implements CargoCancellationReceipt {}
}
