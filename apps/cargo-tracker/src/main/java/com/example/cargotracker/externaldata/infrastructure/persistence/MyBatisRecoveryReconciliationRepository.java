package com.example.cargotracker.externaldata.infrastructure.persistence;

import com.example.cargotracker.externaldata.domain.model.aggregates.ReconciliationDiscrepancy;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliation;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliationRepository;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualDifferenceKind;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** 復旧照合のリポジトリの MyBatis 実装（Bolt 78）。トランザクションは呼び出し側のサービスが張る。 */
@Repository
public class MyBatisRecoveryReconciliationRepository implements RecoveryReconciliationRepository {

    private final RecoveryReconciliationMapper mapper;

    public MyBatisRecoveryReconciliationRepository(RecoveryReconciliationMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void add(RecoveryReconciliation reconciliation, List<ReconciliationDiscrepancy> discrepancies) {
        mapper.insert(toRow(reconciliation));
        discrepancies.forEach(found -> mapper.insertDiscrepancy(toRow(found)));
    }

    @Override
    public Optional<RecoveryReconciliation> findByOutage(UUID outageId) {
        return mapper.selectByOutage(outageId).map(MyBatisRecoveryReconciliationRepository::toDomain);
    }

    @Override
    public List<ReconciliationDiscrepancy> discrepanciesOf(UUID reconciliationId) {
        return mapper.selectDiscrepancies(reconciliationId).stream()
                .map(MyBatisRecoveryReconciliationRepository::toDomain)
                .toList();
    }

    @Override
    public boolean resolve(
            UUID reconciliationId, int discrepancyNo, String resolution, UUID resolvedBy, Instant resolvedAt) {
        return mapper.resolve(reconciliationId, discrepancyNo, resolution, resolvedBy, utc(resolvedAt)) == 1;
    }

    @Override
    public boolean complete(UUID reconciliationId, UUID confirmedBy, Instant completedAt) {
        return mapper.complete(reconciliationId, confirmedBy, utc(completedAt)) == 1;
    }

    @Override
    public void deleteByOutage(UUID outageId) {
        mapper.deleteDiscrepanciesByOutage(outageId);
        mapper.deleteByOutage(outageId);
    }

    private static RecoveryReconciliationRow toRow(RecoveryReconciliation reconciliation) {
        return new RecoveryReconciliationRow(
                reconciliation.id(),
                reconciliation.outageId(),
                reconciliation.status().name(),
                reconciliation.expectedCount(),
                reconciliation.receivedCount(),
                reconciliation.adoptedCount(),
                reconciliation.duplicateCount(),
                reconciliation.quarantinedCount(),
                reconciliation.discrepancyCount(),
                reconciliation.unattributableCount(),
                reconciliation.startedBy(),
                utc(reconciliation.startedAt()),
                reconciliation.confirmedBy(),
                utc(reconciliation.completedAt()));
    }

    private static ReconciliationDiscrepancyRow toRow(ReconciliationDiscrepancy found) {
        return new ReconciliationDiscrepancyRow(
                found.reconciliationId(),
                found.discrepancyNo(),
                found.manualEntryId(),
                found.receivedRecordId(),
                found.kind().name(),
                found.description(),
                found.resolution(),
                found.resolvedBy(),
                utc(found.resolvedAt()));
    }

    private static RecoveryReconciliation toDomain(RecoveryReconciliationRow row) {
        return new RecoveryReconciliation(
                row.id(),
                row.outageId(),
                ReconciliationStatus.valueOf(row.status()),
                row.expectedCount(),
                row.receivedCount(),
                row.adoptedCount(),
                row.duplicateCount(),
                row.quarantinedCount(),
                row.discrepancyCount(),
                row.unattributableCount(),
                row.startedBy(),
                instant(row.startedAt()),
                row.confirmedBy(),
                instant(row.completedAt()));
    }

    private static ReconciliationDiscrepancy toDomain(ReconciliationDiscrepancyRow row) {
        return new ReconciliationDiscrepancy(
                row.reconciliationId(),
                row.discrepancyNo(),
                row.manualEntryId(),
                row.receivedRecordId(),
                ManualDifferenceKind.valueOf(row.kind()),
                row.description(),
                row.resolution(),
                row.resolvedBy(),
                instant(row.resolvedAt()));
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(OffsetDateTime time) {
        return time == null ? null : time.toInstant();
    }
}
