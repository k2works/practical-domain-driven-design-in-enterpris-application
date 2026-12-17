package com.example.cargotracker.booking.interfaces.api;

import java.util.Objects;
import java.util.UUID;

/**
 * 有人対応へ引き継ぐ申請（予約の公開 API。ADR-025。Bolt 66）。
 *
 * @param bookingId 予約 ID
 * @param trackingNumber 追跡番号の表記
 * @param shipperCompanyId 荷主企業 ID
 * @param requestNo 申請番号
 * @param cancellation 取消しの申請なら真、変更の申請なら偽
 * @param bookingVersionNo 現在の合意の予約版の番号
 * @param detail 申請の内容と理由
 * @param requestedBy 申請した荷主担当者の利用者 ID（有人案件の起票者にする）
 */
public record AmendmentEscalationRequest(
        UUID bookingId,
        String trackingNumber,
        UUID shipperCompanyId,
        int requestNo,
        boolean cancellation,
        int bookingVersionNo,
        String detail,
        UUID requestedBy) {

    public AmendmentEscalationRequest {
        Objects.requireNonNull(bookingId, "bookingId");
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(shipperCompanyId, "shipperCompanyId");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(requestedBy, "requestedBy");
    }
}
