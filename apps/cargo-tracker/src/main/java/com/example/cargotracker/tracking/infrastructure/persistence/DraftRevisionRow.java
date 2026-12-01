package com.example.cargotracker.tracking.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** tracking.draft_revision の行（Bolt 75）。 */
public record DraftRevisionRow(
        UUID id,
        String trackingNumber,
        int revisionNo,
        int targetMilestoneNo,
        String newKind,
        String newLocationUnlocode,
        OffsetDateTime newOccurredAt,
        UUID revisedBy,
        OffsetDateTime revisedAt) {}
