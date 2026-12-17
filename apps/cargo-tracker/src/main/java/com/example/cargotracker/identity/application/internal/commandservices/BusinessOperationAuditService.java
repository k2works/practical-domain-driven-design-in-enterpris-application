package com.example.cargotracker.identity.application.internal.commandservices;

import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditTarget;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 業務の重要操作の記録のサービス（US-17 AC1、ADR-028）。業務の操作のトランザクションの中で監査記録を追記する。追記が失敗したら例外にし、
 * 業務の変更も戻す。トランザクションの外では呼べない（業務の変更と記録を分けて確定させない）。
 */
@Service // JIG がユースケースとして読む印（組み立ては IdentityConfiguration）
public class BusinessOperationAuditService {

    private final AuditRecordRepository auditRecords;

    public BusinessOperationAuditService(AuditRecordRepository auditRecords) {
        this.auditRecords = auditRecords;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(BusinessOperationEntry entry) {
        auditRecords.append(AuditRecord.businessOperation(
                entry.actor().userId(),
                entry.actor().companyId(),
                AuditAction.valueOf(entry.operation().name()),
                new AuditTarget(
                        entry.operation().targetKind().name(),
                        entry.targetId(),
                        String.valueOf(entry.targetVersion()),
                        entry.beforeState(),
                        entry.afterState()),
                entry.occurredAt()));
    }
}
