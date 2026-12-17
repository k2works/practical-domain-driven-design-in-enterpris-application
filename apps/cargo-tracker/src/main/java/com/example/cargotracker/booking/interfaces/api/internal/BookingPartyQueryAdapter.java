package com.example.cargotracker.booking.interfaces.api.internal;

import com.example.cargotracker.booking.application.internal.queryservices.BookingPartyQueryService;
import com.example.cargotracker.booking.interfaces.api.BookingParties;
import com.example.cargotracker.booking.interfaces.api.BookingPartyQuery;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 予約の公開 API（当事者の照会）のインバウンドアダプター（US-19。W14 の Bolt 90）。照会に委ね、結果を公開 API の型に変える。
 */
@Component
public class BookingPartyQueryAdapter implements BookingPartyQuery {

    private final BookingPartyQueryService queryService;

    public BookingPartyQueryAdapter(BookingPartyQueryService queryService) {
        this.queryService = queryService;
    }

    @Override
    public Optional<BookingParties> findByTrackingNumber(String trackingNumber) {
        return queryService
                .find(trackingNumber)
                .map(parties -> new BookingParties(
                        parties.bookingId(),
                        parties.trackingNumber(),
                        parties.shipperCompanyId(),
                        parties.consigneeCompanyId()));
    }
}
