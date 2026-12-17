package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.domain.model.aggregates.AmendmentConfirmationRefusal;

/** 変更中の予約を確定済みに戻す操作の結果（US-05 AC4。Bolt 99-1）。 */
public sealed interface AmendmentConfirmationOutcome {

    /** 確定済みに戻した。 */
    record Confirmed() implements AmendmentConfirmationOutcome {}

    /** 確定しない（変更中でない、経路の再設計の確定が届いていない、料金が済んでいない）。 */
    record Rejected(AmendmentConfirmationRefusal refusal) implements AmendmentConfirmationOutcome {}

    /** 古い画面からの確定（予約が期待版と違う。B-INV-09）。 */
    record Stale() implements AmendmentConfirmationOutcome {}

    /** 追跡番号の予約がない。 */
    record NotFound() implements AmendmentConfirmationOutcome {}

    /** 担当企業の外の予約。画面は存在しない予約と同じ 404 にし、試行を記録する。 */
    record OutOfScope() implements AmendmentConfirmationOutcome {}

    record Forbidden() implements AmendmentConfirmationOutcome {}
}
