package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;

/** 変更・取消しの申請の結果（US-05 AC3。Bolt 64）。 */
public sealed interface AmendmentRequestOutcome {

    record Requested(int requestNo) implements AmendmentRequestOutcome {}

    /** 集荷の実績があるので、申請を記録して有人対応へ引き継いだ（US-05 AC6。Bolt 66）。 */
    record HandedOver(int requestNo, String caseNumber) implements AmendmentRequestOutcome {}

    record Rejected(AmendmentRejection rejection) implements AmendmentRequestOutcome {}

    /** 追跡番号の予約がない。 */
    record NotFound() implements AmendmentRequestOutcome {}

    /** 他社の予約。画面は存在しない予約と同じ 404 にし、試行を記録する（BR-07）。 */
    record OutOfScope() implements AmendmentRequestOutcome {}

    record Forbidden() implements AmendmentRequestOutcome {}
}
