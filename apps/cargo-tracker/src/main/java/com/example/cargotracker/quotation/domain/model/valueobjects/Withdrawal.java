package com.example.cargotracker.quotation.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;

/**
 * 取下げ。荷主が本予約の前に見積依頼を取り下げた記録（US-05 AC2。Bolt 63）。見積りの辞退で終わった輸送要求（US-24）は持たない。
 *
 * @param reason 取下げの理由（必須。前後の空白を除いて 4,000 文字まで）
 * @param withdrawnBy 取り下げた荷主担当者
 * @param withdrawnAt 取下げの時刻
 */
@ValueObject
public record Withdrawal(String reason, UserId withdrawnBy, UtcInstant withdrawnAt) {

    public Withdrawal {
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(withdrawnBy, "withdrawnBy");
        Objects.requireNonNull(withdrawnAt, "withdrawnAt");
    }
}
