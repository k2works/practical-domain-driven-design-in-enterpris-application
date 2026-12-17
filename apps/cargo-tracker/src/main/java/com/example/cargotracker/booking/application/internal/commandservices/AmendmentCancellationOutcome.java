package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.domain.model.aggregates.AmendmentCancellationRefusal;

/** 変更中の予約を取りやめる操作の結果（US-05 AC4。Bolt 101-1）。 */
public sealed interface AmendmentCancellationOutcome {

    /** 変更前の合意のまま確定済みに戻した。 */
    record Cancelled() implements AmendmentCancellationOutcome {}

    /** 取りやめない（変更中でない）。 */
    record Rejected(AmendmentCancellationRefusal refusal) implements AmendmentCancellationOutcome {}

    /** 古い画面からの取りやめ（予約が期待版と違う。B-INV-09）。 */
    record Stale() implements AmendmentCancellationOutcome {}

    /** 追跡番号の予約がない。 */
    record NotFound() implements AmendmentCancellationOutcome {}

    /** 担当企業の外の予約。画面は存在しない予約と同じ 404 にし、試行を記録する。 */
    record OutOfScope() implements AmendmentCancellationOutcome {}

    record Forbidden() implements AmendmentCancellationOutcome {}
}
