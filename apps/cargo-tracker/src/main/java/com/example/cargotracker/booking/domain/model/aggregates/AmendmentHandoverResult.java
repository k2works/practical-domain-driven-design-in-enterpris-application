package com.example.cargotracker.booking.domain.model.aggregates;

import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;

/**
 * 申請を有人対応へ引き継いだ結果（US-05 AC6。Bolt 66）。
 *
 * @param booking 引き継ぎを反映した予約（状態・輸送段階・予約版・集約の版は変えない）
 * @param request 引き継いだ申請
 */
public record AmendmentHandoverResult(Booking booking, AmendmentRequest request) {}
