package com.example.cargotracker.identity.application.internal.queryservices;

import java.time.LocalDate;
import java.util.Objects;

/**
 * 監査証跡の照会の条件（US-17。Bolt 68）。
 *
 * @param from 開始日（日本時間）
 * @param to 終了日（日本時間。含む）
 * @param targetType 対象の種類（指定しなければ空の文字列）
 * @param targetId 対象の ID（指定しなければ空の文字列。前後の空白は除く）
 */
public record AuditTrailQuery(LocalDate from, LocalDate to, String targetType, String targetId, int page) {

    public AuditTrailQuery {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(targetType, "targetType");
        targetId = Objects.requireNonNull(targetId, "targetId").strip();
    }
}
