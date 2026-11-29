package com.example.cargotracker.booking.application.internal.queryservices;

import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;

/** 変更・取消しの申請の判断の画面の照会の結果（US-05 AC5。Bolt 65）。 */
public sealed interface AmendmentDecisionPage {

    record Found(Booking booking, AmendmentRequest request) implements AmendmentDecisionPage {}

    record NotFound() implements AmendmentDecisionPage {}

    /** 担当企業の外の予約。画面は存在しない予約と同じ 404 にし、試行を記録する。申請の有無は示さない。 */
    record OutOfScope() implements AmendmentDecisionPage {}
}
