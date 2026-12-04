package com.example.cargotracker.booking.application.internal.commandservices;

/** 予約への新しい経路版の割当ての結果（入力ポートの戻り値。US-08 AC1。Bolt 84-2）。 */
public enum RouteReassignmentOutcome {
    /** 新しい予約版を足して保存した。 */
    REASSIGNED,
    /** すでに同じ新しい経路版を指している（再配信。何もしない）。 */
    ALREADY_REASSIGNED,
    /** 予約がない（その見積りの予約が確定していない）。 */
    BOOKING_NOT_FOUND,
    /** 取消済みの予約。 */
    BOOKING_CANCELLED,
    /** 配送完了の予約。 */
    BOOKING_COMPLETED,
    /** 変更中の予約。 */
    BOOKING_UNDER_AMENDMENT,
    /** 現在の合意の経路版が、差し替え前として伝えられた経路版と一致しない。 */
    PREVIOUS_VERSION_MISMATCH
}
