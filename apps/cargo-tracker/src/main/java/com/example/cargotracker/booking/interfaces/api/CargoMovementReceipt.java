package com.example.cargotracker.booking.interfaces.api;

/** 貨物が動いたかの確かめの結果（予約の公開 API。ADR-024。Bolt 65-1）。 */
public sealed interface CargoMovementReceipt {

    record NotMoved() implements CargoMovementReceipt {}

    /** 採用済みか確認中の実績がある。 */
    record Moved() implements CargoMovementReceipt {}

    /** その予約の追跡の記録がない（追跡の開始の前）。 */
    record TrackingNotStarted() implements CargoMovementReceipt {}
}
