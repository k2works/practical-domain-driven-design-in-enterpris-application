package com.example.cargotracker.tracking.domain.model.aggregates;

import com.example.cargotracker.tracking.domain.events.DeliveryConfirmed;
import com.example.cargotracker.tracking.domain.events.PickupMilestoneAdopted;
import com.example.cargotracker.tracking.domain.events.TrackingPlacedUnderReview;
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionApprovalRejectionReason;
import java.util.Objects;
import java.util.Optional;

/**
 * 訂正の承認の結果。追跡記録が訂正の承認を判定した結果で、呼び手が保存するか、画面が反映の影響として示す（Bolt 74。前例は
 * {@link MilestoneAdoption}）。判定は何も書かない。
 */
public sealed interface CorrectionApproval {

    /**
     * 反映した。原実績の値は残す（T-INV-01）。呼び手は保存の後に、あるイベントを発行する。
     *
     * @param trackingRecord 反映した追跡記録
     * @param correction 反映した訂正
     * @param placedUnderReview 反映で新しく確認中に入ったときの DE-18
     * @param pickupAdopted 反映で新しく採用の集荷ができたときの DE-09
     * @param deliveryConfirmed 反映で新しく採用の引渡しができたときの DE-10
     */
    record Approved(
            TrackingRecord trackingRecord,
            Correction correction,
            Optional<TrackingPlacedUnderReview> placedUnderReview,
            Optional<PickupMilestoneAdopted> pickupAdopted,
            Optional<DeliveryConfirmed> deliveryConfirmed)
            implements CorrectionApproval {

        public Approved {
            Objects.requireNonNull(trackingRecord, "trackingRecord");
            Objects.requireNonNull(correction, "correction");
            Objects.requireNonNull(placedUnderReview, "placedUnderReview");
            Objects.requireNonNull(pickupAdopted, "pickupAdopted");
            Objects.requireNonNull(deliveryConfirmed, "deliveryConfirmed");
        }
    }

    /**
     * 受け付けない。
     *
     * @param reason 理由
     */
    record Rejected(CorrectionApprovalRejectionReason reason) implements CorrectionApproval {

        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
