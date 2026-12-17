package com.example.cargotracker.identity.application.internal.commandservices;

import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 権限のない監査証跡の照会の試行を監査記録 {@code AUDIT_ACCESS_DENIED} に書くサービス（US-17 AC2、IA-INV-08。Bolt 68）。認可の拒否の処理
 * から同じ request の中で呼び、自分のトランザクションで書く。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code IdentityConfiguration} が担う。
 */
@Service
public class AuditAccessDenialService {

    private final AuditRecordRepository auditRecords;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public AuditAccessDenialService(
            AuditRecordRepository auditRecords, Clock clock, TransactionTemplate transactionTemplate) {
        this.auditRecords = auditRecords;
        this.clock = clock;
        this.transactionTemplate = transactionTemplate;
    }

    public void recordDenied(UserId actor, CompanyId actorCompany) {
        transactionTemplate.executeWithoutResult(status -> auditRecords.append(
                AuditRecord.auditAccessDenied(actor, actorCompany, new UtcInstant(clock.instant()))));
    }
}
