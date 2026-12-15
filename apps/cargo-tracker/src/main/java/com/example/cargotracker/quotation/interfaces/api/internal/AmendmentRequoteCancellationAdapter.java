package com.example.cargotracker.quotation.interfaces.api.internal;

import com.example.cargotracker.quotation.application.internal.commandservices.QuotationCommandService;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequoteCancellation;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 見積りの公開 API（予約の変更の取りやめ）のインバウンドアダプター（US-05 AC4。Bolt 101-1）。予約の取りやめのトランザクションの中だけで
 * 呼べる（{@code MANDATORY}）。公開 API の型をコマンドの入力に変える。
 */
@Component
public class AmendmentRequoteCancellationAdapter implements AmendmentRequoteCancellation {

    private final QuotationCommandService service;

    public AmendmentRequoteCancellationAdapter(QuotationCommandService service) {
        this.service = service;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int voidRequoted(String transportRequestNumber, UUID agreedQuotationId, AuthenticatedActor operator) {
        TransportRequestNumber number;
        try {
            number = TransportRequestNumber.parse(transportRequestNumber);
        } catch (IllegalArgumentException _) {
            return 0;
        }
        return service.voidRequotedForAmendmentCancellation(number, new QuotationId(agreedQuotationId), operator);
    }
}
