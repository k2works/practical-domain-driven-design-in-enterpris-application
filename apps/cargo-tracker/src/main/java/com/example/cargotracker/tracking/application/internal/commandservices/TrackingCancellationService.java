package com.example.cargotracker.tracking.application.internal.commandservices;

import com.example.cargotracker.tracking.domain.model.aggregates.TrackingCancellation;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 予約の取消しを追跡に反映する入力ポート（ADR-024。Bolt 65）。予約の取消しの承認のトランザクションの中で呼ぶので、呼び手のトランザクションが
 * なければ失敗する。追跡の記録の行を押さえるので、実績の登録・採用とは直列になる。
 */
@Service
public class TrackingCancellationService {

    private final TrackingRecordRepository repository;

    public TrackingCancellationService(TrackingRecordRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public TrackingCancellationOutcome cancelBeforePickup(UUID bookingId, TrackingNumber trackingNumber) {
        Optional<TrackingRecord> found = locked(bookingId, trackingNumber);
        if (found.isEmpty()) {
            return TrackingCancellationOutcome.TRACKING_NOT_STARTED;
        }
        return switch (found.get().cancelBeforePickup()) {
            case TrackingCancellation.Cancelled(TrackingRecord cancelled) -> {
                repository.saveBookingStatus(cancelled);
                yield TrackingCancellationOutcome.CANCELLED;
            }
            case TrackingCancellation.AlreadyCancelled _ -> TrackingCancellationOutcome.CANCELLED;
            case TrackingCancellation.CargoMoved _ -> TrackingCancellationOutcome.CARGO_MOVED;
        };
    }

    /** 貨物が動いたかを確かめる。追跡は変えない（変更の承認。Bolt 65-1）。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public CargoMovementOutcome checkBeforePickup(UUID bookingId, TrackingNumber trackingNumber) {
        return locked(bookingId, trackingNumber)
                .map(trackingRecord ->
                        trackingRecord.cargoMoved() ? CargoMovementOutcome.MOVED : CargoMovementOutcome.NOT_MOVED)
                .orElse(CargoMovementOutcome.TRACKING_NOT_STARTED);
    }

    private Optional<TrackingRecord> locked(UUID bookingId, TrackingNumber trackingNumber) {
        return repository
                .findByTrackingNumberForUpdate(trackingNumber)
                .filter(trackingRecord -> trackingRecord.bookingId().equals(bookingId));
    }
}
