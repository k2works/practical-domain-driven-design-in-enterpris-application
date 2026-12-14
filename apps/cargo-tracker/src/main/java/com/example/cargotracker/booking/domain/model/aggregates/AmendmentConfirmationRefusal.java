package com.example.cargotracker.booking.domain.model.aggregates;

/** 変更中の予約を確定済みに戻さない理由（US-05 AC4。Bolt 99-1）。 */
public enum AmendmentConfirmationRefusal {
    /** 変更中の予約でない。 */
    NOT_UNDER_AMENDMENT,
    /** 経路の再設計の確定がまだ届いていない（最新の版が現在の合意と同じ経路版）。 */
    ROUTE_NOT_RESOLVED,
    /** 料金の再見積りと荷主の再承認が済んでいない（Bolt 100 まで）。 */
    PRICE_NOT_RESOLVED
}
