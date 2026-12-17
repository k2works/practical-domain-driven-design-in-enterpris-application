package com.example.cargotracker.tracking.interfaces.api.internal;

import com.example.cargotracker.booking.interfaces.api.AmendmentEscalation;
import com.example.cargotracker.booking.interfaces.api.AmendmentEscalationReceipt;
import com.example.cargotracker.booking.interfaces.api.AmendmentEscalationRequest;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.application.internal.commands.OpenAmendmentCaseCommand;
import com.example.cargotracker.tracking.application.internal.commandservices.AmendmentCaseOpener;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import org.springframework.stereotype.Component;

/**
 * 予約の公開 API {@link AmendmentEscalation} の追跡の実装（ADR-025。Bolt 66）。追跡の入力ポートに委ね、受付番号を返す。
 */
@Component
public class AmendmentEscalationAdapter implements AmendmentEscalation {

    private final AmendmentCaseOpener opener;

    public AmendmentEscalationAdapter(AmendmentCaseOpener opener) {
        this.opener = opener;
    }

    @Override
    public AmendmentEscalationReceipt escalate(AmendmentEscalationRequest request) {
        return new AmendmentEscalationReceipt(opener.open(new OpenAmendmentCaseCommand(
                        request.bookingId(),
                        new TrackingNumber(request.trackingNumber()),
                        new CompanyId(request.shipperCompanyId()),
                        request.requestNo(),
                        request.cancellation(),
                        request.bookingVersionNo(),
                        request.detail(),
                        new UserId(request.requestedBy())))
                .value());
    }
}
