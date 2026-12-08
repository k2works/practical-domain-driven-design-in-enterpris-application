package com.example.cargotracker.identity.acceptance;

import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordSearch;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditSearchCriteria;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditTarget;
import com.example.cargotracker.identity.domain.model.valueobjects.RecordedOperation;
import com.example.cargotracker.identity.domain.model.valueobjects.SuspensionRecord;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** 監査記録のメモリ上の代役（業務ルール層の受入シナリオと照会のサービスの単体テスト。Bolt 68）。検索は MyBatis の実装と同じ条件と順。 */
public final class InMemoryAuditRecordRepository implements AuditRecordRepository, AuditRecordSearch {

    private final List<AuditRecord> records = new ArrayList<>();

    @Override
    public void append(AuditRecord auditRecord) {
        records.add(auditRecord);
    }

    @Override
    public List<AuditRecord> findByActorUserId(UserId actor) {
        return records.stream().filter(each -> actor.equals(each.actorUserId())).toList();
    }

    @Override
    public Optional<SuspensionRecord> findLatestUserSuspension(UserId target) {
        throw new UnsupportedOperationException("照会のテストは使わない");
    }

    @Override
    public boolean existsByActionAndTarget(AuditAction action, String targetType, String targetId) {
        throw new UnsupportedOperationException("照会のテストは使わない");
    }

    @Override
    public Set<RecordedOperation> recordedOperations(UtcInstant from, UtcInstant until) {
        return records.stream()
                .filter(each -> !each.occurredAt().instant().isBefore(from.instant())
                        && each.occurredAt().instant().isBefore(until.instant()))
                .filter(each -> each.target() != null && each.target().version() != null)
                .map(each -> new RecordedOperation(
                        each.action().name(), each.target().id(), each.target().version()))
                .collect(Collectors.toSet());
    }

    @Override
    public List<AuditRecord> search(AuditSearchCriteria criteria, int offset, int limit) {
        return records.stream()
                .filter(each ->
                        !each.occurredAt().instant().isBefore(criteria.from().instant()))
                .filter(each ->
                        each.occurredAt().instant().isBefore(criteria.until().instant()))
                .filter(each -> matches(
                        criteria.targetType(),
                        Optional.ofNullable(each.target()).map(AuditTarget::type)))
                .filter(each -> matches(
                        criteria.targetId(), Optional.ofNullable(each.target()).map(AuditTarget::id)))
                .sorted(Comparator.comparing(
                                (AuditRecord each) -> each.occurredAt().instant())
                        .thenComparing(each -> each.id().toString()))
                .skip(offset)
                .limit(limit)
                .toList();
    }

    /** シナリオごとに空にする。 */
    public void clear() {
        records.clear();
    }

    private static boolean matches(Optional<String> wanted, Optional<String> actual) {
        return wanted.isEmpty() || wanted.equals(actual);
    }
}
