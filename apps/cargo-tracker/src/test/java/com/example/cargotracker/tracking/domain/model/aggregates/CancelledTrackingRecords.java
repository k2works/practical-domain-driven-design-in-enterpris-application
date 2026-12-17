package com.example.cargotracker.tracking.domain.model.aggregates;

import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneLog;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackedBookingStatus;

/** 実績のある追跡記録を取消済みの状態に組み立てるテストの部品（Bolt 74。実績があると取消しの操作は通らない）。 */
final class CancelledTrackingRecords {

    private CancelledTrackingRecords() {}

    static TrackingRecord cancelled(TrackingRecord current) {
        return TrackingRecord.reconstitute(
                current.trackingNumber(),
                current.bookingId(),
                current.shipperCompanyId(),
                current.consigneeCompanyId(),
                TrackedBookingStatus.CANCELLED,
                current.schedule(),
                current.currentStatus(),
                current.statusBasisMilestoneNo(),
                current.underReviewReason(),
                new MilestoneLog(current.recordedMilestones(), current.draftRevisions(), current.corrections()),
                current.originalEta(),
                current.latestEta(),
                current.latestEstimateBasis(),
                current.lastAcquiredAt(),
                current.nextExpectedAt(),
                current.voyageArrival(),
                current.startedAt(),
                current.aggregateVersion());
    }
}
