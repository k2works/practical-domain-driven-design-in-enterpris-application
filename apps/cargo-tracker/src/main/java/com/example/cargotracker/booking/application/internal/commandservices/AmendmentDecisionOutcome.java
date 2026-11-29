package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;

/** 申請の判断の結果（US-05 AC5。Bolt 65）。 */
public sealed interface AmendmentDecisionOutcome {

    record Decided() implements AmendmentDecisionOutcome {}

    record Rejected(AmendmentDecisionRejection rejection) implements AmendmentDecisionOutcome {}

    /** 追跡番号の予約か申請番号の申請がない。 */
    record NotFound() implements AmendmentDecisionOutcome {}

    /** 担当企業の外の予約。画面は存在しない予約と同じ 404 にし、試行を記録する。 */
    record OutOfScope() implements AmendmentDecisionOutcome {}

    record Forbidden() implements AmendmentDecisionOutcome {}
}
