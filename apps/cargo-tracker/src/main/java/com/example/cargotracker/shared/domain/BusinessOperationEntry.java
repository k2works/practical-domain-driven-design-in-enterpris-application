package com.example.cargotracker.shared.domain;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import java.util.Objects;

/**
 * 業務の操作の記録の内容。監査記録に残す業務の操作 1 件（US-17 AC1、ADR-028）。変更の前後は状態のコードだけを持ち、理由などの自由記述と
 * 個人情報は入れない。
 *
 * @param operation 操作
 * @param actor 操作者
 * @param targetId 対象の ID（業務番号。{@code target_id} の {@code VARCHAR(100)} に収まる形）
 * @param targetVersion 対象の版や番号
 * @param beforeState 操作の前の状態のコード
 * @param afterState 操作の後の状態のコード
 * @param occurredAt 業務の判断の時刻
 */
@ValueObject
public record BusinessOperationEntry(
        BusinessOperation operation,
        AuthenticatedActor actor,
        String targetId,
        int targetVersion,
        String beforeState,
        String afterState,
        UtcInstant occurredAt) {

    public BusinessOperationEntry {
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(beforeState, "beforeState");
        Objects.requireNonNull(afterState, "afterState");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
