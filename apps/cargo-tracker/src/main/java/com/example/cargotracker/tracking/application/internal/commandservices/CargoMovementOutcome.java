package com.example.cargotracker.tracking.application.internal.commandservices;

/** 貨物が動いたかの確かめの結果（ADR-024。Bolt 65-1）。 */
public enum CargoMovementOutcome {
    NOT_MOVED,
    MOVED,
    TRACKING_NOT_STARTED
}
