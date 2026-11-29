package com.example.cargotracker.booking.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/** booking.amendment_request の行（Bolt 64・65）。判断の列は承認待ちなら null。有人案件の列は、書くようになる Bolt で足す。 */
public record AmendmentRequestRow(
        UUID id,
        UUID bookingId,
        int requestNo,
        String kind,
        String status,
        UUID requestedBy,
        OffsetDateTime requestedAt,
        String reason,
        UUID decidedBy,
        OffsetDateTime decidedAt,
        String decisionNote,
        Boolean priceAffected,
        Boolean routeAffected) {}
