package com.example.cargotracker.identity.application.internal.outboundservices.acl;

import com.example.cargotracker.booking.interfaces.api.BookingPartyQuery;
import com.example.cargotracker.identity.domain.model.valueobjects.InvitableBooking;
import java.util.Optional;

/**
 * 予約の当事者。腐敗防止層で、予約の公開 API（{@link BookingPartyQuery}）を呼び、結果の型をこの層の外に出さない（ADR-017。US-19。
 * W14 の Bolt 90）。
 */
public class BookingPartyLookup {

    private final BookingPartyQuery query;

    public BookingPartyLookup(BookingPartyQuery query) {
        this.query = query;
    }

    /** 追跡番号から、招待の対象の予約を引く。追跡番号の形が誤り・予約がない・荷受人が分からない予約なら空。 */
    public Optional<InvitableBooking> find(String trackingNumber) {
        return query.findByTrackingNumber(trackingNumber)
                .map(parties -> new InvitableBooking(
                        parties.bookingId(),
                        parties.trackingNumber(),
                        parties.shipperCompanyId(),
                        parties.consigneeCompanyId()));
    }
}
