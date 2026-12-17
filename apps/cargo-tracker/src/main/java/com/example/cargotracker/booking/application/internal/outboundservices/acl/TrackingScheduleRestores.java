package com.example.cargotracker.booking.application.internal.outboundservices.acl;

import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.booking.interfaces.api.ScheduleRestoreRequest;
import com.example.cargotracker.booking.interfaces.api.TrackingScheduleRestoreGate;
import java.util.UUID;

/** 追跡が実装する予約の公開 API {@link TrackingScheduleRestoreGate} を呼ぶ腐敗防止層（Bolt 101-3）。 */
public class TrackingScheduleRestores {

    private final TrackingScheduleRestoreGate gate;

    public TrackingScheduleRestores(TrackingScheduleRestoreGate gate) {
        this.gate = gate;
    }

    /** 追跡の予定を、予約が戻る経路版へ戻す。取りやめのトランザクションの中で呼ぶ。 */
    public void restore(BookingId bookingId, TrackingNumber trackingNumber, int routeVersionNo, UUID operatorId) {
        gate.restoreSchedule(
                new ScheduleRestoreRequest(bookingId.value(), trackingNumber.value(), routeVersionNo, operatorId));
    }
}
