package com.example.cargotracker.tracking.infrastructure.persistence;

import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEvidence;
import com.example.cargotracker.shared.domain.BusinessOperationEvidenceSource;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Repository;

/** 追跡の重要操作の根拠（US-17 AC3）。 */
@Repository
public class MyBatisTrackingEvidence implements BusinessOperationEvidenceSource {

    private final TrackingEvidenceMapper mapper;

    public MyBatisTrackingEvidence(TrackingEvidenceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Set<BusinessOperation> operations() {
        return Set.of(
                BusinessOperation.MILESTONE_REGISTERED,
                BusinessOperation.MILESTONE_ADOPTED,
                BusinessOperation.CORRECTION_REGISTERED,
                BusinessOperation.CORRECTION_APPROVED,
                BusinessOperation.CORRECTION_DISMISSED);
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
