package com.example.cargotracker.externaldata.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** external_data.reconciliation_discrepancy の 1 行（Bolt 78）。対応の列（Bolt 79）は、未対応の間は空。 */
public record ReconciliationDiscrepancyRow(
        UUID reconciliationId,
        int discrepancyNo,
        UUID manualEntryId,
        UUID receivedRecordId,
        String kind,
        String description,
        String resolution,
        UUID resolvedBy,
        OffsetDateTime resolvedAt) {}
