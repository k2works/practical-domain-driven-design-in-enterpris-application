package com.example.cargotracker.booking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 変更・取消申請の判断の記録。承認か却下をした営業担当者・時刻・理由（US-05 AC5。Bolt 65）。
 *
 * @param decidedBy 判断した営業担当者の利用者 ID
 * @param decidedAt 判断の時刻
 * @param note 判断の理由
 * @param impact 変更の承認で示した影響（変更の承認のほかは空）
 */
@ValueObject
public record AmendmentDecision(UUID decidedBy, UtcInstant decidedAt, String note, Optional<AmendmentImpact> impact) {

    /** 影響を持たない判断（取消しの承認と却下）。 */
    public AmendmentDecision(UUID decidedBy, UtcInstant decidedAt, String note) {
        this(decidedBy, decidedAt, note, Optional.empty());
    }

    public AmendmentDecision {
        Objects.requireNonNull(decidedBy, "decidedBy");
        Objects.requireNonNull(decidedAt, "decidedAt");
        Objects.requireNonNull(note, "note");
        Objects.requireNonNull(impact, "impact");
    }
}
