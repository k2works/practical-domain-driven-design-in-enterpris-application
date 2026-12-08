package com.example.cargotracker.booking.infrastructure.persistence;

import java.time.OffsetDateTime;

/** 重要操作の根拠の行。 */
public record BookingEvidenceRow(String operation, String targetId, int targetVersion, OffsetDateTime occurredAt) {}
