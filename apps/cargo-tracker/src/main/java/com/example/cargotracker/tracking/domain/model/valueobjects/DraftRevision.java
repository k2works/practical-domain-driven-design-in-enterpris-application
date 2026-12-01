package com.example.cargotracker.tracking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;

/**
 * 下書きの修正。採用の前の下書き実績の種類・場所・発生時刻を直した 1 回分の記録（T-INV-07、BR-05。Bolt 75）。取り込んだ値は変えず、
 * 直した値を効く値として重ねる（ADR-026）。修正番号は追跡記録の中で 1 からの連番。
 *
 * @param revisionNo 修正番号
 * @param milestoneNo 対象の実績番号
 * @param value 直した後の値
 * @param revisedBy 直した人
 * @param revisedAt 直した時刻
 */
@ValueObject
public record DraftRevision(
        int revisionNo, int milestoneNo, CorrectedMilestoneValue value, UserId revisedBy, UtcInstant revisedAt) {

    public DraftRevision {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(revisedBy, "revisedBy");
        Objects.requireNonNull(revisedAt, "revisedAt");
    }
}
