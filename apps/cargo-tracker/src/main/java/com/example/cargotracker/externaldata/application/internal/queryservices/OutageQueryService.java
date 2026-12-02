package com.example.cargotracker.externaldata.application.internal.queryservices;

import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource.ApprovalStatus;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSourceRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliation;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliationRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 連携停止の照会（S-18。Bolt 77）。停止の一覧に情報源の名前を付け、開始を記録できる情報源（候補を除く）を提供元・原本種別の順に並べる。詳細は手動情報を
 * 入力の新しい順に付ける。組み立ては {@code externaldata.infrastructure.config} の {@code @Bean} が担う。
 */
@Service
public class OutageQueryService {

    private final OutageRepository outages;
    private final ManualEntryRepository entries;
    private final DataSourceRepository dataSources;
    private final RecoveryReconciliationRepository reconciliations;

    public OutageQueryService(
            OutageRepository outages,
            ManualEntryRepository entries,
            DataSourceRepository dataSources,
            RecoveryReconciliationRepository reconciliations) {
        this.outages = outages;
        this.entries = entries;
        this.dataSources = dataSources;
        this.reconciliations = reconciliations;
    }

    /** 一覧と、開始を記録できる情報源。 */
    @Transactional(readOnly = true)
    public OutageListing listing() {
        List<DataSource> all = dataSources.findAll();
        Map<UUID, DataSource> byId = all.stream().collect(Collectors.toMap(DataSource::id, Function.identity()));
        List<StartableSource> startable = all.stream()
                .filter(source -> source.approvalStatus() != ApprovalStatus.CANDIDATE)
                .sorted(Comparator.comparing(DataSource::provider).thenComparing(DataSource::recordType))
                .map(source -> new StartableSource(source.id(), source.provider(), source.recordType()))
                .toList();
        List<OutageSummary> summaries = outages.findAll().stream()
                .map(outage -> {
                    DataSource source = byId.get(outage.dataSourceId());
                    return new OutageSummary(
                            outage.id(), source.provider(), source.recordType(), outage.startedAt(), outage.endedAt());
                })
                .toList();
        return new OutageListing(startable, summaries);
    }

    /** 停止の詳細。ない停止は空。 */
    @Transactional(readOnly = true)
    public Optional<OutageDetail> detail(UUID outageId) {
        return outages.findById(outageId)
                .flatMap(outage -> dataSources
                        .findById(outage.dataSourceId())
                        .map(source -> new OutageDetail(
                                outage.id(),
                                source.provider(),
                                source.recordType(),
                                outage.startedAt(),
                                outage.endedAt(),
                                entries.findByOutage(outage.id()).stream()
                                        .map(entry -> new OutageDetail.Entry(
                                                entry.targetType(),
                                                entry.targetKey(),
                                                entry.valueSummary(),
                                                entry.sourceRef(),
                                                entry.enteredAt(),
                                                entry.provisional()))
                                        .toList(),
                                reconciliations
                                        .findByOutage(outage.id())
                                        .map(this::viewOf)
                                        .orElse(null))));
    }

    private ReconciliationView viewOf(RecoveryReconciliation reconciliation) {
        return new ReconciliationView(
                reconciliation.id(),
                reconciliation.status(),
                reconciliation.expectedCount(),
                reconciliation.receivedCount(),
                reconciliation.adoptedCount(),
                reconciliation.duplicateCount(),
                reconciliation.quarantinedCount(),
                reconciliation.discrepancyCount(),
                reconciliation.unattributableCount(),
                reconciliation.startedAt(),
                reconciliations.discrepanciesOf(reconciliation.id()).stream()
                        .map(found -> new ReconciliationView.Difference(
                                found.discrepancyNo(),
                                found.kind(),
                                found.description(),
                                found.resolution(),
                                found.resolvedAt()))
                        .toList(),
                reconciliation.completedAt());
    }
}
