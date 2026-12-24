package com.example.cargotracker.booking.interfaces.api;

import com.example.cargotracker.shared.domain.UtcInstant;

/**
 * 経路に影響する変更として承認した申請の、内容と理由（予約の公開 API の戻り値。D-200。Bolt 122）。荷主が自由記述で書いたもので、表示側がエスケープする。
 *
 * @param requestNo 申請番号
 * @param detail 内容と理由（荷主が入力した全文）
 * @param requestedAt 申請した時刻
 */
public record BookingAmendmentRequestNote(int requestNo, String detail, UtcInstant requestedAt) {}
