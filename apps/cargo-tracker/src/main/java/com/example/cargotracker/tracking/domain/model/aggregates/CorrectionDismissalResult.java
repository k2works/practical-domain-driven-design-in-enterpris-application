package com.example.cargotracker.tracking.domain.model.aggregates;

import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissalRefusal;
import java.util.Objects;

/** 訂正の却下の結果（Bolt 74-1）。呼び手が保存する。 */
public sealed interface CorrectionDismissalResult {

    /**
     * 却下した。値と現在状態は変えない。
     *
     * @param trackingRecord 却下した追跡記録
     * @param correction 却下した訂正
     */
    record Dismissed(TrackingRecord trackingRecord, Correction correction) implements CorrectionDismissalResult {

        public Dismissed {
            Objects.requireNonNull(trackingRecord, "trackingRecord");
            Objects.requireNonNull(correction, "correction");
        }
    }

    /**
     * 受け付けない。
     *
     * @param reason 理由
     */
    record Refused(CorrectionDismissalRefusal reason) implements CorrectionDismissalResult {

        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
