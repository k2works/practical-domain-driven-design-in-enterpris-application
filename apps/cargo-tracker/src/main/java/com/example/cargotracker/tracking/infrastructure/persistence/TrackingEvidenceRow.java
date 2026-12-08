package com.example.cargotracker.tracking.infrastructure.persistence;

import java.time.OffsetDateTime;

/** 重要操作の根拠の行。 */
public record TrackingEvidenceRow(String operation, String targetId, int targetVersion, OffsetDateTime occurredAt) {}
