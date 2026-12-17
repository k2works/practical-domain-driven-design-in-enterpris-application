package com.example.cargotracker.booking.domain.model.aggregates;

import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;

/** 貨物予約の申請の判断の結果（US-05 AC5。Bolt 65）。 */
public sealed interface AmendmentDecisionResult {

    /**
     * 判断した。
     *
     * @param booking 判断を反映した予約（集約の版は変えない。保存のときに増やす）
     * @param request 判断した申請
     */
    record Decided(Booking booking, AmendmentRequest request) implements AmendmentDecisionResult {}

    record Refused(AmendmentDecisionRejection rejection) implements AmendmentDecisionResult {}
}
