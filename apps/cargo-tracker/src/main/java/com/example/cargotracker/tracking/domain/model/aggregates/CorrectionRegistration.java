package com.example.cargotracker.tracking.domain.model.aggregates;

import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import java.util.Objects;

/**
 * 訂正の登録の結果。追跡記録が訂正の登録を判定した結果で、呼び手が保存するか、画面が確認の前に同じ判定を試す（Bolt 73。前例は
 * {@link MilestoneAdoption}）。判定は何も書かない。
 */
public sealed interface CorrectionRegistration {

    /**
     * 受け付けた。原実績と現在状態は変えない（T-INV-06）。
     *
     * @param trackingRecord 訂正を足した追跡記録
     * @param correction 足した訂正
     */
    record Registered(TrackingRecord trackingRecord, Correction correction) implements CorrectionRegistration {

        public Registered {
            Objects.requireNonNull(trackingRecord, "trackingRecord");
            Objects.requireNonNull(correction, "correction");
        }
    }

    /**
     * 受け付けない。
     *
     * @param reason 理由
     */
    record Rejected(CorrectionRejectionReason reason) implements CorrectionRegistration {

        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
