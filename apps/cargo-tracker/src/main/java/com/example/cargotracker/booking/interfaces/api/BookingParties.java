package com.example.cargotracker.booking.interfaces.api;

import com.example.cargotracker.shared.domain.CompanyId;
import java.util.Objects;
import java.util.UUID;

/**
 * 予約の当事者（予約の公開 API の照会の結果。US-19。W14 の Bolt 90）。荷受人の招待のために、予約を指す ID と、荷主企業・荷受人企業を渡す。
 * 予約の中身（料金・契約条件・書類など）は渡さない（BR-07）。
 *
 * @param bookingId 予約 ID
 * @param trackingNumber 追跡番号の正規の表記
 * @param shipperCompanyId 荷主企業
 * @param consigneeCompanyId 荷受人企業
 */
public record BookingParties(
        UUID bookingId, String trackingNumber, CompanyId shipperCompanyId, CompanyId consigneeCompanyId) {

    public BookingParties {
        Objects.requireNonNull(bookingId, "bookingId");
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(shipperCompanyId, "shipperCompanyId");
        Objects.requireNonNull(consigneeCompanyId, "consigneeCompanyId");
    }
}
