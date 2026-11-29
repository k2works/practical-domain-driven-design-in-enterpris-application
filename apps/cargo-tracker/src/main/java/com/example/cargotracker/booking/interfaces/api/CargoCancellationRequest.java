package com.example.cargotracker.booking.interfaces.api;

import java.util.Objects;
import java.util.UUID;

/**
 * 取り消す予約（予約の公開 API。ADR-024。Bolt 65）。
 *
 * @param bookingId 予約 ID
 * @param trackingNumber 追跡番号の表記
 */
public record CargoCancellationRequest(UUID bookingId, String trackingNumber) {

    public CargoCancellationRequest {
        Objects.requireNonNull(bookingId, "bookingId");
        Objects.requireNonNull(trackingNumber, "trackingNumber");
    }
}
