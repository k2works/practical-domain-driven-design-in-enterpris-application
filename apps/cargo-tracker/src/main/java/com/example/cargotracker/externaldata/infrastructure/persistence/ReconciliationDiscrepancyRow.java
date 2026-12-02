package com.example.cargotracker.externaldata.infrastructure.persistence;

import java.util.UUID;

/** external_data.reconciliation_discrepancy の 1 行（Bolt 78）。対応の列は Bolt 79 が使うので、ここでは読み書きしない。 */
public record ReconciliationDiscrepancyRow(
        UUID reconciliationId,
        int discrepancyNo,
        UUID manualEntryId,
        UUID receivedRecordId,
        String kind,
        String description) {}
