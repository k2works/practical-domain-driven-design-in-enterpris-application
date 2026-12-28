package com.example.cargotracker.routing.application.internal.outboundservices.acl;

import com.example.cargotracker.booking.interfaces.api.BookingAmendmentRequestQuery;
import com.example.cargotracker.routing.domain.model.valueobjects.AmendmentRequestNote;
import java.util.Optional;
import java.util.UUID;

/**
 * 予約の公開 API（承認した変更の申請の照会）を呼ぶ腐敗防止層（D-200。Bolt 122）。結果を経路設計の言葉にして返し、予約の型はこの部品の外に出さない。
 */
public class BookingAmendmentRequests {

    private final BookingAmendmentRequestQuery query;

    public BookingAmendmentRequests(BookingAmendmentRequestQuery query) {
        this.query = query;
    }

    /** 輸送要求の予約が、経路に影響する変更として承認した申請。なければ空。 */
    public Optional<AmendmentRequestNote> find(UUID transportRequestId, String routingCaseNumber) {
        return query.findApprovedRouteChange(transportRequestId, routingCaseNumber)
                .map(note -> new AmendmentRequestNote(note.requestNo(), note.detail(), note.requestedAt()));
    }
}
