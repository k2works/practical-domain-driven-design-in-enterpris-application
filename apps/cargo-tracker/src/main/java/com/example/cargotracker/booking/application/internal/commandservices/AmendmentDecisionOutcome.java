package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;

/** 申請の判断の結果（US-05 AC5。Bolt 65）。 */
public sealed interface AmendmentDecisionOutcome {

    /** 判断した。{@code bookingStatus} は判断の後の予約の状態（取消済み・変更中・確定済み）。 */
    record Decided(BookingStatus bookingStatus) implements AmendmentDecisionOutcome {}

    record Rejected(AmendmentDecisionRejection rejection) implements AmendmentDecisionOutcome {}

    /** 集荷の実績があるので承認せず、申請を有人対応へ引き継いだ（US-05 AC6。Bolt 66）。 */
    record HandedOver(String caseNumber) implements AmendmentDecisionOutcome {}

    /** 追跡番号の予約か申請番号の申請がない。 */
    record NotFound() implements AmendmentDecisionOutcome {}

    /** 担当企業の外の予約。画面は存在しない予約と同じ 404 にし、試行を記録する。 */
    record OutOfScope() implements AmendmentDecisionOutcome {}

    record Forbidden() implements AmendmentDecisionOutcome {}
}
