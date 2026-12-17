package com.example.cargotracker.quotation.infrastructure.persistence;

import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEvidence;
import com.example.cargotracker.shared.domain.BusinessOperationEvidenceSource;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Repository;

/** 見積依頼と見積りの重要操作の根拠を、自分の表から返す（US-17 AC3）。 */
@Repository
public class MyBatisQuotationEvidence implements BusinessOperationEvidenceSource {

    private static final Set<BusinessOperation> OPERATIONS = Set.of(
            BusinessOperation.TRANSPORT_REQUEST_APPROVED,
            BusinessOperation.TRANSPORT_REQUEST_SENT_BACK,
            BusinessOperation.TRANSPORT_REQUEST_REVISED,
            BusinessOperation.TRANSPORT_REQUEST_WITHDRAWN,
            BusinessOperation.QUOTATION_PRESENTED,
            BusinessOperation.QUOTATION_DECLINED,
            BusinessOperation.QUOTATION_APPROVED);

    private final QuotationEvidenceMapper mapper;

    public MyBatisQuotationEvidence(QuotationEvidenceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Set<BusinessOperation> operations() {
        return OPERATIONS;
    }

    @Override
    public List<BusinessOperationEvidence> find(UtcInstant from, UtcInstant until) {
        return mapper
                .selectEvidence(
                        from.instant().atOffset(ZoneOffset.UTC), until.instant().atOffset(ZoneOffset.UTC))
                .stream()
                .map(row -> new BusinessOperationEvidence(
                        BusinessOperation.valueOf(row.operation()),
                        row.targetId(),
                        row.targetVersion(),
                        new UtcInstant(row.occurredAt().toInstant())))
                .toList();
    }
}
