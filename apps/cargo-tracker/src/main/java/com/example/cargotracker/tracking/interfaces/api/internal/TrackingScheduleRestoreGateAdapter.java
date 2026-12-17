package com.example.cargotracker.tracking.interfaces.api.internal;

import com.example.cargotracker.booking.interfaces.api.ScheduleRestoreRequest;
import com.example.cargotracker.booking.interfaces.api.TrackingScheduleRestoreGate;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingScheduleRestoreService;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import org.springframework.stereotype.Component;

/** 予約の公開 API {@link TrackingScheduleRestoreGate} の追跡の実装（Bolt 101-3）。追跡の入力ポートに委ねる。 */
@Component
public class TrackingScheduleRestoreGateAdapter implements TrackingScheduleRestoreGate {

    private final TrackingScheduleRestoreService restoreService;

    public TrackingScheduleRestoreGateAdapter(TrackingScheduleRestoreService restoreService) {
        this.restoreService = restoreService;
    }

    @Override
    public void restoreSchedule(ScheduleRestoreRequest request) {
        restoreService.restore(
                request.bookingId(),
                new TrackingNumber(request.trackingNumber()),
                request.routeVersionNo(),
                new UserId(request.operatorId()));
    }
}
