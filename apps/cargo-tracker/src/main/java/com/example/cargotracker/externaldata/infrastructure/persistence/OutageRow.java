package com.example.cargotracker.externaldata.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** external_data.outage の 1 行（Bolt 77）。復旧の時刻と記録した人は続いている間は空。 */
public record OutageRow(
        UUID id, UUID dataSourceId, OffsetDateTime startedAt, UUID startedBy, OffsetDateTime endedAt, UUID endedBy) {}
