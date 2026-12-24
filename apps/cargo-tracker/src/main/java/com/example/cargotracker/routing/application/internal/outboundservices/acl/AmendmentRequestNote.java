package com.example.cargotracker.routing.application.internal.outboundservices.acl;

import com.example.cargotracker.shared.domain.UtcInstant;

/**
 * 荷主の変更の申請の内容と理由（経路設計の言葉。D-200。Bolt 122）。予約の公開 API の型は、{@link BookingAmendmentRequests} の外に出さない。
 *
 * @param requestNo 申請番号
 * @param detail 内容と理由（荷主が入力した全文。画面でエスケープする）
 * @param requestedAt 申請した時刻
 */
public record AmendmentRequestNote(int requestNo, String detail, UtcInstant requestedAt) {}
