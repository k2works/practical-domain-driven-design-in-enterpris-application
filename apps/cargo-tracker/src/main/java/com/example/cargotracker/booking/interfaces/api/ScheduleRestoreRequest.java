package com.example.cargotracker.booking.interfaces.api;

import java.util.Objects;
import java.util.UUID;

/**
 * 追跡の予定を戻す依頼（予約の公開 API。Bolt 101-3、台帳 D-198）。
 *
 * @param bookingId 取りやめた予約の ID
 * @param trackingNumber 追跡番号の表記
 * @param routeVersionNo 戻す先の経路版（予約の合意の版）
 * @param operatorId 取りやめた営業担当者の利用者 ID
 */
public record ScheduleRestoreRequest(UUID bookingId, String trackingNumber, int routeVersionNo, UUID operatorId) {

    public ScheduleRestoreRequest {
        Objects.requireNonNull(bookingId, "bookingId");
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(operatorId, "operatorId");
    }
}
