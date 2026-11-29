package com.example.cargotracker.booking.domain.model.aggregates;

import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;

/** 貨物予約の変更・取消しの申請の結果（US-05 AC3。Bolt 64）。 */
public sealed interface AmendmentRequestResult {

    /**
     * 受け付けた。
     *
     * @param booking 申請を足した予約（状態・輸送段階・予約版・集約の版は変えない）
     * @param request 足した申請
     */
    record Accepted(Booking booking, AmendmentRequest request) implements AmendmentRequestResult {}

    record Refused(AmendmentRejection rejection) implements AmendmentRequestResult {}
}
