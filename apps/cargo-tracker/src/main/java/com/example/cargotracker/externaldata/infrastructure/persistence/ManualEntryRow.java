package com.example.cargotracker.externaldata.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** external_data.manual_entry の 1 行（Bolt 77）。 */
public record ManualEntryRow(
        UUID id,
        UUID dataSourceId,
        UUID outageId,
        String sourceRef,
        UUID enteredBy,
        OffsetDateTime enteredAt,
        boolean provisional,
        String targetType,
        String targetKey,
        String valueSummary) {}
