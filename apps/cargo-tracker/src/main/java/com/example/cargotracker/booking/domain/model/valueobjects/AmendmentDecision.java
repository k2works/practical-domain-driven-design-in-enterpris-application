package com.example.cargotracker.booking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;
import java.util.UUID;

/**
 * 変更・取消申請の判断の記録。承認か却下をした営業担当者・時刻・理由（US-05 AC5。Bolt 65）。
 *
 * @param decidedBy 判断した営業担当者の利用者 ID
 * @param decidedAt 判断の時刻
 * @param note 判断の理由
 */
@ValueObject
public record AmendmentDecision(UUID decidedBy, UtcInstant decidedAt, String note) {

    public AmendmentDecision {
        Objects.requireNonNull(decidedBy, "decidedBy");
        Objects.requireNonNull(decidedAt, "decidedAt");
        Objects.requireNonNull(note, "note");
    }
}
