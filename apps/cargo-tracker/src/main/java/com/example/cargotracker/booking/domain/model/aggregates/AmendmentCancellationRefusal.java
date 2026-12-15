package com.example.cargotracker.booking.domain.model.aggregates;

/** 変更中の予約を取りやめない理由（US-05 AC4。Bolt 101-1）。 */
public enum AmendmentCancellationRefusal {
    /** 変更中の予約でない。 */
    NOT_UNDER_AMENDMENT
}
