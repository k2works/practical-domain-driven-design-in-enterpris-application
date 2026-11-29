package com.example.cargotracker.booking.domain.model.entities;

import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.shared.annotation.ddd.Entity;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;
import java.util.UUID;

/**
 * 変更・取消申請。本予約の後の荷主の申請（US-05 AC3。Bolt 64）。申請番号は予約の中の 1 からの連番。
 *
 * @param requestNo 申請番号
 * @param kind 種類
 * @param status 状態
 * @param detail 内容と理由
 * @param requestedBy 申請した荷主担当者の利用者 ID
 * @param requestedAt 申請した時刻
 */
@Entity
public record AmendmentRequest(
        int requestNo,
        AmendmentKind kind,
        AmendmentStatus status,
        String detail,
        UUID requestedBy,
        UtcInstant requestedAt) {

    public AmendmentRequest {
        if (requestNo < 1) {
            throw new IllegalArgumentException("申請番号は 1 以上です: " + requestNo);
        }
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(requestedBy, "requestedBy");
        Objects.requireNonNull(requestedAt, "requestedAt");
    }
}
