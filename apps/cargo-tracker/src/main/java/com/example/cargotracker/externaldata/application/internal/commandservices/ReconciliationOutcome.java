package com.example.cargotracker.externaldata.application.internal.commandservices;

import java.util.UUID;

/** 復旧照合の操作（始める・差異に対応を記録する・完了する）の結果（Bolt 78・79）。 */
public sealed interface ReconciliationOutcome {

    /**
     * 操作を終えた（始めた・作り直した・対応を記録した・完了した）。
     *
     * @param id 復旧照合 ID
     */
    record Done(UUID id) implements ReconciliationOutcome {}

    /**
     * 操作できない。
     *
     * @param reason 理由
     */
    record Refused(Refusal reason) implements ReconciliationOutcome {}

    /** データ責任者でない。 */
    record NotPermitted() implements ReconciliationOutcome {}

    /** 操作できない理由（始める・対応を記録する・完了するで共有）。 */
    enum Refusal {
        /** 停止期間がない。 */
        NOT_FOUND,
        /** 停止が続いている（復旧を記録していない）。 */
        OUTAGE_OPEN,
        /** 照合がすでに完了している（作り直せない）。 */
        ALREADY_COMPLETED,
        /** 期待する件数が負。 */
        EXPECTED_COUNT_NEGATIVE,
        /** 差異の確認が始まっている（対応を記録した差異がある）ので、照合を作り直せない（Bolt 79）。 */
        CONFIRMATION_STARTED,
        /** 復旧照合を始めていない（Bolt 79）。 */
        NOT_STARTED,
        /** 差異の番号がない（Bolt 79）。 */
        DISCREPANCY_NOT_FOUND,
        /** 差異にはもう対応を記録している（Bolt 79）。 */
        ALREADY_RESOLVED,
        /** 対応の記録が空（Bolt 79）。 */
        RESOLUTION_BLANK,
        /** 対応の記録が長すぎる（Bolt 79）。 */
        RESOLUTION_TOO_LONG,
        /** 受信件数と期待する件数が一致しない（Bolt 79）。 */
        COUNTS_MISMATCH,
        /** 対応を記録していない差異が残っている（Bolt 79）。 */
        UNRESOLVED_DISCREPANCIES
    }
}
