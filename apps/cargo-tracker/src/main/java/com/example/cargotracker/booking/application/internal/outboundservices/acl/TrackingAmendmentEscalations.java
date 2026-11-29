package com.example.cargotracker.booking.application.internal.outboundservices.acl;

import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.interfaces.api.AmendmentEscalation;
import com.example.cargotracker.booking.interfaces.api.AmendmentEscalationRequest;

/**
 * 追跡が実装する予約の公開 API {@link AmendmentEscalation} を呼ぶ腐敗防止層（ADR-025。Bolt 66）。予約の申請を公開 API の型に変える。
 */
public class TrackingAmendmentEscalations {

    private final AmendmentEscalation escalation;

    public TrackingAmendmentEscalations(AmendmentEscalation escalation) {
        this.escalation = escalation;
    }

    /**
     * 申請を有人案件にする。呼び手のトランザクションの中で呼ぶ。
     *
     * @return 有人案件の受付番号の表記
     */
    public String escalate(Booking booking, AmendmentRequest request) {
        return escalation
                .escalate(new AmendmentEscalationRequest(
                        booking.id().value(),
                        booking.trackingNumber().value(),
                        booking.shipperCompanyId().value(),
                        request.requestNo(),
                        request.kind() == AmendmentKind.CANCELLATION,
                        booking.agreedVersion().versionNo(),
                        request.detail(),
                        request.requestedBy()))
                .caseNumber();
    }
}
