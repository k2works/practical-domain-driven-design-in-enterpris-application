package com.example.cargotracker.identity.interfaces.api.internal;

import com.example.cargotracker.identity.application.internal.commandservices.BusinessOperationAuditService;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.BusinessOperationRecorder;
import org.springframework.stereotype.Component;

/**
 * 業務の重要操作の記録のポートのインバウンドアダプター（US-17、ADR-028）。業務のコンテキストのコマンドサービスから呼ばれ、
 * アクセス・監査の記録のサービスに委ねる。
 */
@Component
public class BusinessOperationRecorderAdapter implements BusinessOperationRecorder {

    private final BusinessOperationAuditService auditService;

    public BusinessOperationRecorderAdapter(BusinessOperationAuditService auditService) {
        this.auditService = auditService;
    }

    @Override
    public void record(BusinessOperationEntry entry) {
        auditService.record(entry);
    }
}
