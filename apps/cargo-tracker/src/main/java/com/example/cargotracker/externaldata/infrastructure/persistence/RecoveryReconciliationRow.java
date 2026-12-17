package com.example.cargotracker.externaldata.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** external_data.recovery_reconciliation の 1 行（Bolt 78）。確認した人と完了の時刻は完了まで空。 */
public record RecoveryReconciliationRow(
        UUID id,
        UUID outageId,
        String status,
        int expectedCount,
        int receivedCount,
        int adoptedCount,
        int duplicateCount,
        int quarantinedCount,
        int discrepancyCount,
        int unattributableCount,
        UUID startedBy,
        OffsetDateTime startedAt,
        UUID confirmedBy,
        OffsetDateTime completedAt) {}
