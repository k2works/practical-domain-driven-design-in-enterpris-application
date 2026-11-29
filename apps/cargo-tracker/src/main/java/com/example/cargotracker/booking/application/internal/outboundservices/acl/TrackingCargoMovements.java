package com.example.cargotracker.booking.application.internal.outboundservices.acl;

import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.booking.interfaces.api.CargoCancellationReceipt;
import com.example.cargotracker.booking.interfaces.api.CargoCancellationRequest;
import com.example.cargotracker.booking.interfaces.api.CargoMovementGate;
import java.util.Optional;

/**
 * 追跡が実装する予約の公開 API {@link CargoMovementGate} を呼ぶ腐敗防止層（ADR-024。Bolt 65）。公開 API の受領の型を、予約の判断の
 * 拒否の理由に変える。
 */
public class TrackingCargoMovements {

    private final CargoMovementGate gate;

    public TrackingCargoMovements(CargoMovementGate gate) {
        this.gate = gate;
    }

    /**
     * 貨物が動いていなければ、追跡の予約状態を取消済みにする。呼び手のトランザクションの中で呼ぶ。
     *
     * @return 取り消せなければその理由。取り消せたら空
     */
    public Optional<AmendmentDecisionRejection> cancelBeforePickup(BookingId bookingId, TrackingNumber trackingNumber) {
        return switch (gate.cancelBeforePickup(
                new CargoCancellationRequest(bookingId.value(), trackingNumber.value()))) {
            case CargoCancellationReceipt.Cancelled _ -> Optional.empty();
            case CargoCancellationReceipt.CargoMoved _ -> Optional.of(AmendmentDecisionRejection.CARGO_MOVED);
            case CargoCancellationReceipt.TrackingNotStarted _ ->
                Optional.of(AmendmentDecisionRejection.TRACKING_NOT_STARTED);
        };
    }
}
