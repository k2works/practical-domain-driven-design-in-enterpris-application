package com.example.cargotracker.identity.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 参照許可の表（`identity.access_grant`）の 1 行（US-19。W14 の Bolt 90）。受諾の列は Bolt 91 で、取消しの列は Bolt 92 で読み書きする。
 */
public record AccessGrantRow(
        UUID id,
        UUID bookingId,
        UUID consigneeCompanyId,
        UUID consigneeUserId,
        String status,
        OffsetDateTime validUntil,
        UUID invitedBy,
        OffsetDateTime invitedAt,
        OffsetDateTime acceptedAt,
        UUID revokedBy,
        OffsetDateTime revokedAt,
        long version) {}
