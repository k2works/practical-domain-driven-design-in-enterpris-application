package com.example.cargotracker.booking.interfaces.api.internal;

import com.example.cargotracker.booking.application.internal.queryservices.BookingAmendmentQueryService;
import com.example.cargotracker.booking.interfaces.api.BookingAmendmentQuery;
import com.example.cargotracker.booking.interfaces.api.BookingAmendmentState;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 予約の公開 API（変更中かどうかの照会）のインバウンドアダプター（D-199 の H-3b。Bolt 107-3）。照会に委ね、結果を公開 API の型に変える。
 */
@Component
public class BookingAmendmentQueryAdapter implements BookingAmendmentQuery {

    private final BookingAmendmentQueryService queryService;

    public BookingAmendmentQueryAdapter(BookingAmendmentQueryService queryService) {
        this.queryService = queryService;
    }

    @Override
    public Optional<BookingAmendmentState> findByTrackingNumber(String trackingNumber) {
        return queryService
                .find(trackingNumber)
                .map(state -> new BookingAmendmentState(
                        state.amending(), state.agreedRouteVersionNo(), state.routeAffected()));
    }
}
