package com.example.cargotracker.booking.domain.model.aggregates;

/** 料金に影響する変更の再見積りを依頼できない理由（US-05 AC4。Bolt 100-2）。 */
public enum AmendmentRequoteRefusal {
    /** 変更中の予約でない。 */
    NOT_UNDER_AMENDMENT,
    /** 料金に影響する変更の再見積りが要らない（料金に影響しない、またはすでに再承認の見積りを受けた）。 */
    NO_PRICE_REQUOTE_NEEDED,
    /** 経路の再設計の確定がまだ届いていない（料金と経路の両方に影響する変更は、経路が先）。 */
    ROUTE_NOT_RESOLVED
}
