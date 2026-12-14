package com.example.cargotracker.booking.domain.model.aggregates;

/** 再承認された見積りを予約に割り当てない理由（US-05 AC4。Bolt 100-2）。 */
public enum QuotationReassignmentRefusal {
    /** 変更中の予約でない。 */
    NOT_UNDER_AMENDMENT,
    /** 承認した変更が料金に影響しない、または料金の対応がすでに済んでいる。 */
    PRICE_NOT_AFFECTED
}
