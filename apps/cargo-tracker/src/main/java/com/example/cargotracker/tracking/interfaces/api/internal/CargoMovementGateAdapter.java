package com.example.cargotracker.tracking.interfaces.api.internal;

import com.example.cargotracker.booking.interfaces.api.CargoCancellationReceipt;
import com.example.cargotracker.booking.interfaces.api.CargoCancellationRequest;
import com.example.cargotracker.booking.interfaces.api.CargoMovementGate;
import com.example.cargotracker.booking.interfaces.api.CargoMovementReceipt;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingCancellationService;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import org.springframework.stereotype.Component;

/**
 * 予約の公開 API {@link CargoMovementGate} の追跡の実装（ADR-024。Bolt 65）。追跡の入力ポートに委ね、結果を予約の公開 API の型に変える。
 */
@Component
public class CargoMovementGateAdapter implements CargoMovementGate {

    private final TrackingCancellationService cancellationService;

    public CargoMovementGateAdapter(TrackingCancellationService cancellationService) {
        this.cancellationService = cancellationService;
    }

    @Override
    public CargoCancellationReceipt cancelBeforePickup(CargoCancellationRequest request) {
        return switch (cancellationService.cancelBeforePickup(
                request.bookingId(), new TrackingNumber(request.trackingNumber()))) {
            case CANCELLED -> new CargoCancellationReceipt.Cancelled();
            case CARGO_MOVED -> new CargoCancellationReceipt.CargoMoved();
            case TRACKING_NOT_STARTED -> new CargoCancellationReceipt.TrackingNotStarted();
        };
    }

    @Override
    public CargoMovementReceipt checkBeforePickup(CargoCancellationRequest request) {
        return switch (cancellationService.checkBeforePickup(
                request.bookingId(), new TrackingNumber(request.trackingNumber()))) {
            case NOT_MOVED -> new CargoMovementReceipt.NotMoved();
            case MOVED -> new CargoMovementReceipt.Moved();
            case TRACKING_NOT_STARTED -> new CargoMovementReceipt.TrackingNotStarted();
        };
    }
}
