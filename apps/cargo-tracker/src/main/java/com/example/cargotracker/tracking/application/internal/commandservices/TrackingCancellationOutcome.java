package com.example.cargotracker.tracking.application.internal.commandservices;

/** 予約の取消しの反映の結果（ADR-024。Bolt 65）。 */
public enum TrackingCancellationOutcome {
    CANCELLED,
    CARGO_MOVED,
    TRACKING_NOT_STARTED
}
