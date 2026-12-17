package com.example.cargotracker.booking.domain.model.aggregates;

/** 予約に新しい経路版を割り当てない理由（US-08 AC1。Bolt 84-2）。 */
public enum RouteReassignmentRefusal {
    /** 取消済みの予約。 */
    BOOKING_CANCELLED,
    /** 配送完了の予約。 */
    BOOKING_COMPLETED,
    /** 変更中の予約（確定していない予約版を持つ。変更の確定の後に割り当てる）。 */
    BOOKING_UNDER_AMENDMENT,
    /** 現在の合意の経路版が、差し替え前として伝えられた経路版と一致しない。 */
    PREVIOUS_VERSION_MISMATCH,
    /** 予約の変更の承認による再設計の確定が、変更中でない予約に届いた（変更を取りやめた後など。D-199 の Q-2）。 */
    AMENDMENT_NOT_PENDING
}
