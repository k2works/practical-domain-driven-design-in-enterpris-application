package com.example.cargotracker.externaldata.domain.model.aggregates;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** メモリ上の復旧照合のリポジトリ（テスト用。Bolt 78）。停止期間ごとに 1 つ。 */
public class InMemoryRecoveryReconciliationRepository implements RecoveryReconciliationRepository {

    private final Map<UUID, RecoveryReconciliation> byOutage = new ConcurrentHashMap<>();
    private final Map<UUID, List<ReconciliationDiscrepancy>> discrepancies = new ConcurrentHashMap<>();

    /** シナリオの開始時に消す（受入シナリオ）。 */
    public void clear() {
        byOutage.clear();
        discrepancies.clear();
    }

    @Override
    public void add(RecoveryReconciliation reconciliation, List<ReconciliationDiscrepancy> found) {
        Objects.requireNonNull(reconciliation, "reconciliation");
        if (byOutage.containsKey(reconciliation.outageId())) {
            throw new IllegalStateException("同じ停止期間の復旧照合がもうある: " + reconciliation.outageId());
        }
        byOutage.put(reconciliation.outageId(), reconciliation);
        discrepancies.put(reconciliation.id(), List.copyOf(found));
    }

    @Override
    public Optional<RecoveryReconciliation> findByOutage(UUID outageId) {
        return Optional.ofNullable(byOutage.get(outageId));
    }

    @Override
    public List<ReconciliationDiscrepancy> discrepanciesOf(UUID reconciliationId) {
        return discrepancies.getOrDefault(reconciliationId, List.of()).stream()
                .sorted(Comparator.comparingInt(ReconciliationDiscrepancy::discrepancyNo))
                .toList();
    }

    @Override
    public void deleteByOutage(UUID outageId) {
        RecoveryReconciliation removed = byOutage.remove(outageId);
        if (removed != null) {
            discrepancies.remove(removed.id());
        }
    }
}
