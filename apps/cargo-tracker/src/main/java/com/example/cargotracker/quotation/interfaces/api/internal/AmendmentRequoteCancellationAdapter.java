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
        // 予約が持つ番号は必ず正しい形。誤りは呼び出しの誤りなので、黙って 0 にせず例外のまま伝える（Bolt 108）
        TransportRequestNumber number = TransportRequestNumber.parse(transportRequestNumber);
        return service.voidRequotedForAmendmentCancellation(number, new QuotationId(agreedQuotationId), operator);
    }
}
