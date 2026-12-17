package com.example.cargotracker.identity.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.shared.domain.CompanyId;
import java.util.Objects;
import java.util.UUID;

/**
 * 招待の対象の予約。予約の公開 API から写した、招待に要る値だけ（US-19。W14 の Bolt 90）。予約の中身は持たない（BR-07）。
 *
 * @param bookingId 予約 ID
 * @param trackingNumber 追跡番号
 * @param shipperCompanyId 荷主企業
 * @param consigneeCompanyId 予約の荷受人企業
 */
@ValueObject
public record InvitableBooking(
        UUID bookingId, String trackingNumber, CompanyId shipperCompanyId, CompanyId consigneeCompanyId) {

    public InvitableBooking {
        Objects.requireNonNull(bookingId, "bookingId");
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(shipperCompanyId, "shipperCompanyId");
        Objects.requireNonNull(consigneeCompanyId, "consigneeCompanyId");
    }
}
