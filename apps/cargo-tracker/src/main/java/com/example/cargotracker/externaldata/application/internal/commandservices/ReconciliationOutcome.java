package com.example.cargotracker.externaldata.application.internal.commandservices;

import java.util.UUID;

/** 復旧照合を始めた結果（Bolt 78）。 */
public sealed interface ReconciliationOutcome {

    /**
     * 始めた（作り直した）。
     *
     * @param id 復旧照合 ID
     */
    record Done(UUID id) implements ReconciliationOutcome {}

    /**
     * 始められない。
     *
     * @param reason 理由
     */
    record Refused(Refusal reason) implements ReconciliationOutcome {}

    /** データ責任者でない。 */
    record NotPermitted() implements ReconciliationOutcome {}

    /** 始められない理由。 */
    enum Refusal {
        /** 停止期間がない。 */
        NOT_FOUND,
        /** 停止が続いている（復旧を記録していない）。 */
        OUTAGE_OPEN,
        /** 照合がすでに完了している（作り直せない）。 */
        ALREADY_COMPLETED,
        /** 期待する件数が負。 */
        EXPECTED_COUNT_NEGATIVE
    }
}
