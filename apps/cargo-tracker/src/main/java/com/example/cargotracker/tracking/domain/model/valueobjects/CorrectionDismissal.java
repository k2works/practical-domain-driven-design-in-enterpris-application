package com.example.cargotracker.tracking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;

/**
 * 訂正の却下。承認待ちの訂正を反映しないと判断した記録（Bolt 74-1。台帳 D-181。仮）。
 *
 * @param dismissedBy 却下した追跡管理者（登録した本人なら取り下げ）
 * @param dismissedAt 却下の時刻
 * @param reason 却下の理由
 */
@ValueObject
public record CorrectionDismissal(UserId dismissedBy, UtcInstant dismissedAt, String reason) {

    public CorrectionDismissal {
        Objects.requireNonNull(dismissedBy, "dismissedBy");
        Objects.requireNonNull(dismissedAt, "dismissedAt");
        Objects.requireNonNull(reason, "reason");
    }
}
