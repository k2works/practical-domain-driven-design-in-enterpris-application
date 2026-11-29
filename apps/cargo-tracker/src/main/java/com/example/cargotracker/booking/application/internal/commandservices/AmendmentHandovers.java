package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingAmendmentEscalations;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentHandoverResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentHandover;
import com.example.cargotracker.shared.domain.UtcInstant;

/** 承認待ちの申請を有人案件にして、受付番号を申請に残す手順（申請・判断・集荷の通知の 3 つが使う。Bolt 66）。 */
final class AmendmentHandovers {

    private AmendmentHandovers() {}

    static AmendmentHandoverResult handOver(
            TrackingAmendmentEscalations escalations, Booking booking, AmendmentRequest request, UtcInstant at) {
        String caseNumber = escalations.escalate(booking, request);
        return booking.handOver(request.requestNo(), new AmendmentHandover(at, caseNumber));
    }
}
