package com.example.cargotracker.tracking.domain.model.aggregates;

import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevision;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevisionRefusal;
import java.util.Objects;

/** 下書き実績の修正の結果（Bolt 75）。 */
public sealed interface DraftRevisionResult {

    /**
     * 直した。
     *
     * @param trackingRecord 修正を足した追跡記録
     * @param revision 足した修正
     */
    record Revised(TrackingRecord trackingRecord, DraftRevision revision) implements DraftRevisionResult {

        public Revised {
            Objects.requireNonNull(trackingRecord, "trackingRecord");
            Objects.requireNonNull(revision, "revision");
        }
    }

    /**
     * 受け付けない。
     *
     * @param reason 理由
     */
    record Refused(DraftRevisionRefusal reason) implements DraftRevisionResult {

        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
