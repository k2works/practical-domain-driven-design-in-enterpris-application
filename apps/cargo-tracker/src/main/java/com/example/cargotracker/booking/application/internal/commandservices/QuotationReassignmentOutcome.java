package com.example.cargotracker.booking.application.internal.commandservices;

/** 予約への再承認された見積りの割当ての結果（入力ポートの戻り値。US-05 AC4。Bolt 100-2）。 */
public enum QuotationReassignmentOutcome {
    /** 確定していない予約版を足して保存した。 */
    REASSIGNED,
    /** すでに同じ見積りを指している、または現在の合意の見積り（再配信。何もしない）。 */
    ALREADY_REASSIGNED,
    /** 予約がない（その輸送要求の予約が確定していない。通常の荷主の承認で起きる）。 */
    BOOKING_NOT_FOUND,
    /** 変更中の予約でない。 */
    NOT_UNDER_AMENDMENT,
    /** 承認した変更が料金に影響しない。 */
    PRICE_NOT_AFFECTED
}
