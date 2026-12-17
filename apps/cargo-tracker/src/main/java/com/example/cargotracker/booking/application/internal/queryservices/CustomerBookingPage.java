package com.example.cargotracker.booking.application.internal.queryservices;

import com.example.cargotracker.booking.application.sagas.BookingSagaStatus;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;

/** C-07 予約の詳細（荷主）の照会の結果（US-05 AC3。Bolt 64）。 */
public sealed interface CustomerBookingPage {

    record Found(Booking booking, BookingSagaStatus sagaStatus) implements CustomerBookingPage {}

    record NotFound() implements CustomerBookingPage {}

    /** 他社の予約。画面は存在しない予約と同じ 404 にし、試行を記録する（BR-07）。 */
    record OutOfScope() implements CustomerBookingPage {}
}
