package com.example.cargotracker.quotation.infrastructure.persistence;

import java.time.OffsetDateTime;

/** 重要操作の根拠の行。 */
public record QuotationEvidenceRow(String operation, String targetId, int targetVersion, OffsetDateTime occurredAt) {}
