package com.example.cargotracker.identity.acceptance;

import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEvidence;
import com.example.cargotracker.shared.domain.BusinessOperationEvidenceSource;
import com.example.cargotracker.shared.domain.ScopedResourceKind;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 業務の表の代わりの根拠。見積依頼・見積り・経路の操作を返せる（実装の SQL は結合テストで確かめる）。 */
public class FakeEvidenceSource implements BusinessOperationEvidenceSource {

    private final List<BusinessOperationEvidence> evidence = new ArrayList<>();

    public void add(BusinessOperationEvidence entry) {
        evidence.add(entry);
    }

    @Override
    public Set<BusinessOperation> operations() {
        Set<ScopedResourceKind> kinds = Set.of(
                ScopedResourceKind.TRANSPORT_REQUEST, ScopedResourceKind.QUOTATION, ScopedResourceKind.ROUTING_CASE);
        return Arrays.stream(BusinessOperation.values())
                .filter(operation -> kinds.contains(operation.targetKind()))
                .collect(Collectors.toSet());
    }

    @Override
    public List<BusinessOperationEvidence> find(UtcInstant from, UtcInstant until) {
        return evidence.stream()
                .filter(each -> !each.occurredAt().instant().isBefore(from.instant())
                        && each.occurredAt().instant().isBefore(until.instant()))
                .toList();
    }
}
