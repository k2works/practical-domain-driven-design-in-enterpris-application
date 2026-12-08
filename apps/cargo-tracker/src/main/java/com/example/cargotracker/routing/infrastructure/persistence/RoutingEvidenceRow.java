package com.example.cargotracker.routing.infrastructure.persistence;

import java.time.OffsetDateTime;

/** 重要操作の根拠の行。 */
public record RoutingEvidenceRow(String operation, String targetId, int targetVersion, OffsetDateTime occurredAt) {}
