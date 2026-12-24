package com.example.cargotracker.booking.interfaces.api.internal;

import com.example.cargotracker.booking.application.internal.queryservices.BookingAmendmentRequestQueryService;
import com.example.cargotracker.booking.interfaces.api.BookingAmendmentRequestNote;
import com.example.cargotracker.booking.interfaces.api.BookingAmendmentRequestQuery;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 予約の公開 API（承認した変更の申請の照会）のインバウンドアダプター（D-200。Bolt 122）。照会に委ね、結果を公開 API の型に変える。 */
@Component
public class BookingAmendmentRequestQueryAdapter implements BookingAmendmentRequestQuery {

    private final BookingAmendmentRequestQueryService queryService;

    public BookingAmendmentRequestQueryAdapter(BookingAmendmentRequestQueryService queryService) {
        this.queryService = queryService;
    }

    @Override
    public Optional<BookingAmendmentRequestNote> findApprovedRouteChange(
            UUID transportRequestId, String routingCaseNumber) {
        return queryService
                .findApprovedRouteChange(transportRequestId, routingCaseNumber)
                .map(request ->
                        new BookingAmendmentRequestNote(request.requestNo(), request.detail(), request.requestedAt()));
    }
}
