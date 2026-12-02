package com.example.cargotracker.externaldata.application.internal.commandservices;

import com.example.cargotracker.externaldata.application.internal.commands.CompleteReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commands.ResolveDiscrepancyCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome.Done;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome.NotPermitted;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome.Refusal;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome.Refused;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSourceRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.Outage;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.ReceivedRecord;
import com.example.cargotracker.externaldata.domain.model.aggregates.ReceivedRecordRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.ReconciliationDiscrepancy;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliation;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliationRepository;
import com.example.cargotracker.externaldata.domain.model.rules.ReconciliationRule;
import com.example.cargotracker.externaldata.domain.model.rules.ReconciliationRule.Finding;
import com.example.cargotracker.externaldata.domain.model.rules.ReconciliationRule.Result;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 復旧照合のサービス（Bolt 78、US-15 AC3、BR-12、CP-78-1〜CP-78-4）。データ責任者が、復旧を記録した停止期間の原本を分類別に数え、受信件数と期待する件数を照合し、
 * 手動情報との差異を残す。外部データはトランザクションスクリプト（ADR-002）で、1 つのトランザクションで役割 → 対象 → 定めの順に確かめ、停止の行を読み取って待たせ
 * （同時の照合と重ならないようにする）、規則（{@link ReconciliationRule}）の結果を保存する。照合中なら作り直し（前の照合を差異ごと消して書き直す）、完了していれば断る。
 */
@Service // JIG がユースケースとして読む印（組み立ては ExternalDataConfiguration）
public class ReconciliationService {

    private final OutageRepository outages;
    private final ManualEntryRepository entries;
    private final DataSourceRepository dataSources;
    private final ReceivedRecordRepository receivedRecords;
    private final RecoveryReconciliationRepository reconciliations;
    private final Clock clock;

    public ReconciliationService(
            OutageRepository outages,
            ManualEntryRepository entries,
            DataSourceRepository dataSources,
            ReceivedRecordRepository receivedRecords,
            RecoveryReconciliationRepository reconciliations,
            Clock clock) {
        this.outages = outages;
        this.entries = entries;
        this.dataSources = dataSources;
        this.receivedRecords = receivedRecords;
        this.reconciliations = reconciliations;
        this.clock = clock;
    }

    /**
     * 復旧照合を始める（照合中なら作り直す）。
     *
     * @param actor 操作者（データ責任者）
     * @param command 開始のコマンド
     */
    @Transactional
    public ReconciliationOutcome start(AuthenticatedActor actor, StartReconciliationCommand command) {
        if (!actor.hasRole(Role.DATA_STEWARD)) {
            return new NotPermitted();
        }
        if (command.expectedCount() < 0) {
            return new Refused(Refusal.EXPECTED_COUNT_NEGATIVE);
        }
        Optional<Outage> found = outages.findByIdForUpdate(command.outageId());
        if (found.isEmpty()) {
            return new Refused(Refusal.NOT_FOUND);
        }
        Outage outage = found.get();
        if (outage.open()) {
            return new Refused(Refusal.OUTAGE_OPEN);
        }
        Optional<RecoveryReconciliation> existing = reconciliations.findByOutage(outage.id());
        if (existing.isPresent()) {
            Refusal refusal = rebuildRefusal(existing.get());
            if (refusal != null) {
                return new Refused(refusal);
            }
        }
        DataSource source = dataSources.findById(outage.dataSourceId()).orElseThrow();
        List<ReceivedRecord> records =
                receivedRecords.ofDataSourceAcquiredBetween(source.id(), outage.startedAt(), outage.endedAt());
        Result result = ReconciliationRule.reconcile(source.recordType(), records, entries.findByOutage(outage.id()));
        RecoveryReconciliation reconciliation = new RecoveryReconciliation(
                UUID.randomUUID(),
                outage.id(),
                ReconciliationStatus.IN_PROGRESS,
                command.expectedCount(),
                result.receivedLineCount(),
                result.adopted(),
                result.duplicate(),
                result.quarantined(),
                result.discrepancy(),
                receivedRecords.countWithoutAcquiredTimeSince(source.id(), outage.startedAt()),
                actor.userId().value(),
                now(),
                null,
                null);
        existing.ifPresent(previous -> reconciliations.deleteByOutage(outage.id()));
        reconciliations.add(reconciliation, discrepancies(reconciliation.id(), result.findings()));
        return new Done(reconciliation.id());
    }

    /** 作り直せない理由。完了している、または差異の確認が始まっているときは作り直せない（CP-79-2）。 */
    private Refusal rebuildRefusal(RecoveryReconciliation existing) {
        if (existing.status() == ReconciliationStatus.COMPLETED) {
            return Refusal.ALREADY_COMPLETED;
        }
        return reconciliations.discrepanciesOf(existing.id()).stream().anyMatch(ReconciliationDiscrepancy::resolved)
                ? Refusal.CONFIRMATION_STARTED
                : null;
    }

    /**
     * 差異に対応を記録する（Bolt 79、US-15 AC4、CP-79-1）。差異 1 件に 1 回だけで、修正しない。
     *
     * @param actor 操作者（データ責任者）
     * @param command 対応のコマンド
     */
    @Transactional
    public ReconciliationOutcome resolve(AuthenticatedActor actor, ResolveDiscrepancyCommand command) {
        if (!actor.hasRole(Role.DATA_STEWARD)) {
            return new NotPermitted();
        }
        Optional<RecoveryReconciliation> found = lockedReconciliation(command.outageId());
        if (found.isEmpty()) {
            return new Refused(
                    outages.findById(command.outageId()).isEmpty() ? Refusal.NOT_FOUND : Refusal.NOT_STARTED);
        }
        RecoveryReconciliation reconciliation = found.get();
        Refusal refusal = resolutionRefusal(reconciliation, command);
        if (refusal != null) {
            return new Refused(refusal);
        }
        boolean saved = reconciliations.resolve(
                reconciliation.id(),
                command.discrepancyNo(),
                command.resolution().strip(),
                actor.userId().value(),
                now());
        return saved ? new Done(reconciliation.id()) : new Refused(Refusal.ALREADY_RESOLVED);
    }

    private Refusal resolutionRefusal(RecoveryReconciliation reconciliation, ResolveDiscrepancyCommand command) {
        if (reconciliation.status() == ReconciliationStatus.COMPLETED) {
            return Refusal.ALREADY_COMPLETED;
        }
        String text = command.resolution();
        if (text == null || text.isBlank()) {
            return Refusal.RESOLUTION_BLANK;
        }
        if (text.strip().codePointCount(0, text.strip().length()) > ReconciliationDiscrepancy.RESOLUTION_MAX_LENGTH) {
            return Refusal.RESOLUTION_TOO_LONG;
        }
        Optional<ReconciliationDiscrepancy> target = reconciliations.discrepanciesOf(reconciliation.id()).stream()
                .filter(found -> found.discrepancyNo() == command.discrepancyNo())
                .findFirst();
        if (target.isEmpty()) {
            return Refusal.DISCREPANCY_NOT_FOUND;
        }
        return target.get().resolved() ? Refusal.ALREADY_RESOLVED : null;
    }

    /**
     * 復旧照合を完了にする（Bolt 79、US-15 AC4、ED-INV-05、CP-79-2）。受信件数が期待する件数と一致し、すべての差異に対応が記録されているときだけ。
     *
     * @param actor 操作者（データ責任者。確認者として残る）
     * @param command 完了のコマンド
     */
    @Transactional
    public ReconciliationOutcome complete(AuthenticatedActor actor, CompleteReconciliationCommand command) {
        if (!actor.hasRole(Role.DATA_STEWARD)) {
            return new NotPermitted();
        }
        Optional<RecoveryReconciliation> found = lockedReconciliation(command.outageId());
        if (found.isEmpty()) {
            return new Refused(
                    outages.findById(command.outageId()).isEmpty() ? Refusal.NOT_FOUND : Refusal.NOT_STARTED);
        }
        RecoveryReconciliation reconciliation = found.get();
        Refusal refusal = completionRefusal(reconciliation);
        if (refusal != null) {
            return new Refused(refusal);
        }
        boolean saved =
                reconciliations.complete(reconciliation.id(), actor.userId().value(), now());
        return saved ? new Done(reconciliation.id()) : new Refused(Refusal.ALREADY_COMPLETED);
    }

    private Refusal completionRefusal(RecoveryReconciliation reconciliation) {
        if (reconciliation.status() == ReconciliationStatus.COMPLETED) {
            return Refusal.ALREADY_COMPLETED;
        }
        if (!reconciliation.countsMatch()) {
            return Refusal.COUNTS_MISMATCH;
        }
        return reconciliations.discrepanciesOf(reconciliation.id()).stream().anyMatch(found -> !found.resolved())
                ? Refusal.UNRESOLVED_DISCREPANCIES
                : null;
    }

    /** 停止の行を読み取って待たせ（同時の操作と重ならないようにする）、停止期間の復旧照合を引く。 */
    private Optional<RecoveryReconciliation> lockedReconciliation(java.util.UUID outageId) {
        return outages.findByIdForUpdate(outageId).flatMap(outage -> reconciliations.findByOutage(outage.id()));
    }

    private static List<ReconciliationDiscrepancy> discrepancies(UUID reconciliationId, List<Finding> findings) {
        return IntStream.range(0, findings.size())
                .mapToObj(index -> {
                    Finding finding = findings.get(index);
                    return new ReconciliationDiscrepancy(
                            reconciliationId,
                            index + 1,
                            finding.entry().id(),
                            finding.original() == null
                                    ? null
                                    : finding.original().id(),
                            finding.kind(),
                            finding.description());
                })
                .toList();
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
