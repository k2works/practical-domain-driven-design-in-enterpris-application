package com.example.cargotracker.booking.application.internal.outboundservices.acl;

import com.example.cargotracker.quotation.interfaces.api.AmendmentRequoteCancellation;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.UUID;

/**
 * 見積りの公開 API（予約の変更の取りやめ）を呼ぶ腐敗防止層（US-05 AC4。Bolt 101-1）。見積りの型は、この部品の外に出さない。取りやめの
 * トランザクションの中で呼ぶ（見積りの側が同じトランザクションに加わる）。
 */
public class QuotationAmendmentCancellations {

    private final AmendmentRequoteCancellation cancellation;

    public QuotationAmendmentCancellations(AmendmentRequoteCancellation cancellation) {
        this.cancellation = cancellation;
    }

    /**
     * 再見積りで作った新しい見積りを無効にする。
     *
     * @param transportRequestNumber 業務番号の表記
     * @param agreedQuotationId 予約が合意している見積りの ID
     * @param operator 操作者（営業担当者）
     * @return 無効にした見積りの数
     */
    public int voidRequoted(String transportRequestNumber, UUID agreedQuotationId, AuthenticatedActor operator) {
        return cancellation.voidRequoted(transportRequestNumber, agreedQuotationId, operator);
    }
}
