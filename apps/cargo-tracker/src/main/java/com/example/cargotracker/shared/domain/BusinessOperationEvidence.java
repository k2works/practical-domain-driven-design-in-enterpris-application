package com.example.cargotracker.shared.domain;

import java.util.Objects;

/**
 * 業務の表にある重要操作の根拠（US-17 AC3。Bolt 68-2-1）。番号・版・時刻だけを持ち、業務の内容は持たない。監査記録の対象の番号と版と
 * 同じ形にする。
 */
public record BusinessOperationEvidence(
        BusinessOperation operation, String targetId, int targetVersion, UtcInstant occurredAt) {

    public BusinessOperationEvidence {
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
