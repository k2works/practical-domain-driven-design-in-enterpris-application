package com.example.cargotracker.identity.application.internal.queryservices;

import com.example.cargotracker.identity.domain.model.valueobjects.AuditInspection;
import java.util.List;
import java.util.Objects;

/** 監査証跡の照会の結果（US-17。Bolt 68）。 */
public sealed interface AuditTrailResult {

    /**
     * 照会できた。
     *
     * @param entries 発生時刻の古い順の行（上限まで）
     * @param truncated 上限を超える記録があったか
     * @param limit 上限の件数
     */
    record Found(List<AuditTrailEntry> entries, int page, boolean hasNext, int limit, AuditInspection inspection)
            implements AuditTrailResult {

        public Found {
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        }
    }

    record Invalid(AuditTrailProblem problem) implements AuditTrailResult {}

    /** 監査担当者でない。何も開示しない。 */
    record Forbidden() implements AuditTrailResult {}
}
