package com.example.cargotracker.identity.application.internal.queryservices;

import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import java.util.Objects;
import java.util.Optional;

/**
 * 監査証跡の 1 行。
 *
 * @param auditRecord 監査記録
 * @param actorName 主体の利用者の今の表示名（主体がいないか、利用者の行がなければ空）
 * @param companyName 主体の企業の今の名前（企業がないか、行がなければ空）
 */
public record AuditTrailEntry(AuditRecord auditRecord, Optional<String> actorName, Optional<String> companyName) {

    public AuditTrailEntry {
        Objects.requireNonNull(auditRecord, "auditRecord");
        Objects.requireNonNull(actorName, "actorName");
        Objects.requireNonNull(companyName, "companyName");
    }
}
