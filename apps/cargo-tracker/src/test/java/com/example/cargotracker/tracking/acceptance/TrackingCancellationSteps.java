package com.example.cargotracker.tracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.tracking.domain.model.valueobjects.TrackedBookingStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import io.cucumber.java.ja.ならば;

/** 予約の取消しが追跡の予約状態に反映されることのステップ定義（ADR-024。Bolt 65）。 */
public class TrackingCancellationSteps {

    private final InMemoryTrackingRecordRepository repository;

    public TrackingCancellationSteps(InMemoryTrackingRecordRepository repository) {
        this.repository = repository;
    }

    @ならば("追跡番号 {string} の追跡の予約状態は {string} である")
    public void 追跡の予約状態(String trackingNumber, String status) {
        TrackedBookingStatus expected =
                switch (status) {
                    case "確定" -> TrackedBookingStatus.CONFIRMED;
                    case "取消済み" -> TrackedBookingStatus.CANCELLED;
                    default -> throw new IllegalArgumentException("知らない予約状態: " + status);
                };
        assertThat(repository.findByTrackingNumber(new TrackingNumber(trackingNumber)))
                .hasValueSatisfying(
                        tracked -> assertThat(tracked.bookingStatus()).isEqualTo(expected));
    }
}
