package com.example.cargotracker.identity.acceptance;

import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEvidence;
import com.example.cargotracker.shared.domain.BusinessOperationEvidenceSource;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 業務の表の代わりの根拠。すべての操作を返せる（実装の SQL は結合テストで確かめる）。 */
public class FakeEvidenceSource implements BusinessOperationEvidenceSource {

    private final List<BusinessOperationEvidence> evidence = new ArrayList<>();

    public void add(BusinessOperationEvidence entry) {
        evidence.add(entry);
    }

    @Override
    public Set<BusinessOperation> operations() {
        return Set.of(BusinessOperation.values());
    }

    @Override
    public List<BusinessOperationEvidence> find(UtcInstant from, UtcInstant until) {
        return evidence.stream()
                .filter(each -> !each.occurredAt().instant().isBefore(from.instant())
                        && each.occurredAt().instant().isBefore(until.instant()))
                .toList();
    }
}
