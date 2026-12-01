package com.example.cargotracker.tracking.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** tracking.correction の行（Bolt 73）。 */
public record CorrectionRow(
        UUID id,
        String trackingNumber,
        int correctionNo,
        int targetMilestoneNo,
        String newKind,
        String newLocationUnlocode,
        OffsetDateTime newOccurredAt,
        String reason,
        String status,
        UUID registeredBy,
        OffsetDateTime registeredAt,
        UUID approvedBy,
        OffsetDateTime approvedAt,
        UUID rejectedBy,
        OffsetDateTime rejectedAt,
        String rejectionReason) {}
