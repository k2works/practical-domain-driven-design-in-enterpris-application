package com.example.cargotracker.externaldata.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.externaldata.application.internal.commands.CompleteReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commands.ResolveDiscrepancyCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome.Done;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome.NotPermitted;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome.Refusal;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome.Refused;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource.ApprovalStatus;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryDataSourceRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryExternalRecordRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryIngestionRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryOutageRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryReceivedRecordRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryRecoveryReconciliationRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.Ingestion;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntry;
import com.example.cargotracker.externaldata.domain.model.aggregates.Outage;
import com.example.cargotracker.externaldata.domain.model.aggregates.ReceivedRecord;
import com.example.cargotracker.externaldata.domain.model.aggregates.ReconciliationDiscrepancy;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliation;
import com.example.cargotracker.externaldata.domain.model.valueobjects.Classification;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualDifferenceKind;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PayloadHash;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PayloadObjectKey;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PhysicalLineRange;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ReceivedValue;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 復旧照合のサービス（Bolt 78、US-15 AC3、CP-78-2〜CP-78-4）。メモリの実装と固定の Clock で確かめる。 */
class ReconciliationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T03:00:00Z");
    private static final Instant START = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant END = Instant.parse("2026-12-01T12:00:00Z");
    private static final UUID STEWARD_ID = UUID.fromString("00000000-0000-0000-0000-000000780010");
    private static final UUID SOURCE_ID = UUID.fromString("00000000-0000-0000-0000-000000780011");
    private static final AuthenticatedActor STEWARD = actor(STEWARD_ID, Role.DATA_STEWARD);

    private final InMemoryDataSourceRepository dataSources = new InMemoryDataSourceRepository();
    private final InMemoryOutageRepository outages = new InMemoryOutageRepository();
    private final InMemoryManualEntryRepository entries = new InMemoryManualEntryRepository();
    private final InMemoryIngestionRepository ingestions = new InMemoryIngestionRepository();
    private final InMemoryReceivedRecordRepository receivedRecords =
            new InMemoryReceivedRecordRepository(ingestions, new InMemoryExternalRecordRepository());
    private final InMemoryRecoveryReconciliationRepository reconciliations =
            new InMemoryRecoveryReconciliationRepository();
    private final ReconciliationService service = new ReconciliationService(
            outages, entries, dataSources, receivedRecords, reconciliations, Clock.fixed(NOW, ZoneOffset.UTC));

    private static AuthenticatedActor actor(UUID id, Role role) {
        return new AuthenticatedActor(new UserId(id), new CompanyId(UUID.randomUUID()), Set.of(role), "操作者", "運営会社");
    }

    private Outage endedOutage() {
        dataSources.add(new DataSource(SOURCE_ID, "運送会社A", "VOYAGE", ApprovalStatus.APPROVED));
        Outage outage =
                Outage.start(UUID.randomUUID(), SOURCE_ID, START, STEWARD_ID).end(STEWARD_ID, END);
        outages.add(Outage.start(outage.id(), SOURCE_ID, START, STEWARD_ID));
        outages.end(outage);
        return outage;
    }

    private Ingestion ingestion(Instant ingestedAt) {
        Ingestion ingestion = new Ingestion(
                UUID.randomUUID(),
                SOURCE_ID,
                PayloadObjectKey.newIngestionFile(),
                PayloadHash.of(new byte[] {2}),
                new UserId(STEWARD_ID),
                ingestedAt,
                3,
                null,
                0);
        ingestions.add(ingestion);
        return ingestion;
    }

    private void received(
            Ingestion ingestion, Classification classification, String key, String summary, Instant acquiredAt) {
        receivedRecords.add(new ReceivedRecord(
                UUID.randomUUID(),
                acquiredAt == null ? null : UUID.randomUUID(),
                ingestion.id(),
                PayloadHash.of(new byte[] {1}),
                PayloadObjectKey.newRecordPayload(),
                acquiredAt,
                classification,
                null,
                NOW,
                new PhysicalLineRange(2, 2),
                acquiredAt == null ? null : new ReceivedValue(key, summary)));
    }

    private void manual(Outage outage, String key, String value) {
        entries.add(ManualEntry.register(
                UUID.randomUUID(),
                outage,
                "電話",
                STEWARD_ID,
                END.minusSeconds(60),
                ManualEntryTargetType.VOYAGE,
                key,
                value));
    }

    @Test
    void 停止期間の原本を分類別に数え受信件数と手動情報との差異を保存する() {
        Outage outage = endedOutage();
        Ingestion ingestion = ingestion(NOW.minusSeconds(60));
        received(ingestion, Classification.ADOPTED, "V1", "JPTYO を出港", START.plusSeconds(60));
        received(ingestion, Classification.ADOPTED, "V2", "JPYOK を出港", START.plusSeconds(120));
        received(ingestion, Classification.DUPLICATE, "V1", "JPTYO を出港", START.plusSeconds(180));
        manual(outage, "V1", "JPTYO を出港");
        manual(outage, "V2", "別の内容");
        manual(outage, "V9", "原本がない");

        ReconciliationOutcome outcome = service.start(STEWARD, new StartReconciliationCommand(outage.id(), 3));

        RecoveryReconciliation saved = reconciliations.findByOutage(outage.id()).orElseThrow();
        assertThat(((Done) outcome).id()).isEqualTo(saved.id());
        assertThat(saved.status()).isEqualTo(ReconciliationStatus.IN_PROGRESS);
        assertThat(saved.adoptedCount()).isEqualTo(2);
        assertThat(saved.duplicateCount()).isEqualTo(1);
        assertThat(saved.quarantinedCount()).isZero();
        assertThat(saved.discrepancyCount()).isZero();
        assertThat(saved.receivedCount()).isEqualTo(3);
        assertThat(saved.expectedCount()).isEqualTo(3);
        assertThat(saved.countsMatch()).isTrue();
        assertThat(saved.startedBy()).isEqualTo(STEWARD_ID);
        assertThat(saved.startedAt()).isEqualTo(NOW);
        assertThat(reconciliations.discrepanciesOf(saved.id()))
                .extracting(found -> found.kind())
                .containsExactlyInAnyOrder(ManualDifferenceKind.VALUE_DIFFERS, ManualDifferenceKind.NO_ORIGINAL);
        assertThat(reconciliations.discrepanciesOf(saved.id()))
                .extracting(found -> found.discrepancyNo())
                .containsExactly(1, 2);
    }

    @Test
    void 停止期間の外の原本は数えず取得時刻のない原本は結びつけられない件数に数える() {
        Outage outage = endedOutage();
        Ingestion ingestion = ingestion(NOW.minusSeconds(60));
        received(ingestion, Classification.ADOPTED, "V1", "a", START.minusSeconds(1));
        received(ingestion, Classification.ADOPTED, "V2", "b", END.plusSeconds(1));
        received(ingestion, Classification.ADOPTED, "V3", "c", START);
        received(ingestion, Classification.ADOPTED, "V4", "d", END);
        received(ingestion, Classification.QUARANTINED, null, null, null);
        Ingestion before = ingestion(START.minusSeconds(60));
        received(before, Classification.QUARANTINED, null, null, null);

        service.start(STEWARD, new StartReconciliationCommand(outage.id(), 0));

        RecoveryReconciliation saved = reconciliations.findByOutage(outage.id()).orElseThrow();
        assertThat(saved.adoptedCount()).isEqualTo(2);
        assertThat(saved.unattributableCount()).isEqualTo(1);
        assertThat(saved.countsMatch()).isFalse();
    }

    @Test
    void 受信件数と期待する件数が違えば一致しないまま保存する() {
        Outage outage = endedOutage();
        received(ingestion(NOW.minusSeconds(60)), Classification.ADOPTED, "V1", "a", START.plusSeconds(1));

        service.start(STEWARD, new StartReconciliationCommand(outage.id(), 5));

        RecoveryReconciliation saved = reconciliations.findByOutage(outage.id()).orElseThrow();
        assertThat(saved.receivedCount()).isEqualTo(1);
        assertThat(saved.expectedCount()).isEqualTo(5);
        assertThat(saved.countsMatch()).isFalse();
    }

    @Test
    void 続いている停止には照合を始められない() {
        dataSources.add(new DataSource(SOURCE_ID, "運送会社A", "VOYAGE", ApprovalStatus.APPROVED));
        Outage open = Outage.start(UUID.randomUUID(), SOURCE_ID, START, STEWARD_ID);
        outages.add(open);

        assertThat(service.start(STEWARD, new StartReconciliationCommand(open.id(), 0)))
                .isEqualTo(new Refused(Refusal.OUTAGE_OPEN));
        assertThat(reconciliations.findByOutage(open.id())).isEmpty();
    }

    @Test
    void ない停止と負の期待する件数は断る() {
        Outage outage = endedOutage();

        assertThat(service.start(STEWARD, new StartReconciliationCommand(UUID.randomUUID(), 0)))
                .isEqualTo(new Refused(Refusal.NOT_FOUND));
        assertThat(service.start(STEWARD, new StartReconciliationCommand(outage.id(), -1)))
                .isEqualTo(new Refused(Refusal.EXPECTED_COUNT_NEGATIVE));
        assertThat(reconciliations.findByOutage(outage.id())).isEmpty();
    }

    @Test
    void データ責任者以外は始められない() {
        Outage outage = endedOutage();

        assertThat(service.start(
                        actor(UUID.randomUUID(), Role.TRACKING_MANAGER),
                        new StartReconciliationCommand(outage.id(), 0)))
                .isEqualTo(new NotPermitted());
        assertThat(reconciliations.findByOutage(outage.id())).isEmpty();
    }

    @Test
    void 照合中ならもう一度始めると期待する件数と差異を作り直し照合は1つのままである() {
        Outage outage = endedOutage();
        manual(outage, "V9", "原本がない");
        service.start(STEWARD, new StartReconciliationCommand(outage.id(), 0));
        UUID first = reconciliations.findByOutage(outage.id()).orElseThrow().id();
        received(ingestion(NOW.minusSeconds(30)), Classification.ADOPTED, "V9", "原本がない", START.plusSeconds(5));

        service.start(STEWARD, new StartReconciliationCommand(outage.id(), 1));

        RecoveryReconciliation again = reconciliations.findByOutage(outage.id()).orElseThrow();
        assertThat(again.id()).isNotEqualTo(first);
        assertThat(again.expectedCount()).isEqualTo(1);
        assertThat(again.countsMatch()).isTrue();
        assertThat(reconciliations.discrepanciesOf(first)).isEmpty();
        assertThat(reconciliations.discrepanciesOf(again.id())).isEmpty();
    }

    @Test
    void 完了した照合は作り直せない() {
        Outage outage = endedOutage();
        RecoveryReconciliation completed = new RecoveryReconciliation(
                UUID.randomUUID(),
                outage.id(),
                ReconciliationStatus.COMPLETED,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                STEWARD_ID,
                NOW,
                STEWARD_ID,
                NOW);
        reconciliations.add(completed, List.of());

        assertThat(service.start(STEWARD, new StartReconciliationCommand(outage.id(), 0)))
                .isEqualTo(new Refused(Refusal.ALREADY_COMPLETED));
        assertThat(reconciliations.findByOutage(outage.id())).contains(completed);
    }

    // --- 差異の確認と完了（Bolt 79、US-15 AC4、CP-79-1・CP-79-2） ---

    /** 手動情報 1 件（原本なしの差異 1 件）で、期待する件数 0 の照合を始める。 */
    private Outage startedWithOneDiscrepancy(int expectedCount) {
        Outage outage = endedOutage();
        manual(outage, "V9", "原本がない");
        service.start(STEWARD, new StartReconciliationCommand(outage.id(), expectedCount));
        return outage;
    }

    private ReconciliationOutcome resolve(Outage outage, int no, String text) {
        return service.resolve(STEWARD, new ResolveDiscrepancyCommand(outage.id(), no, text));
    }

    private ReconciliationOutcome complete(Outage outage) {
        return service.complete(STEWARD, new CompleteReconciliationCommand(outage.id()));
    }

    @Test
    void 差異に対応を記録すると記録した人と時刻が残る() {
        Outage outage = startedWithOneDiscrepancy(0);

        ReconciliationOutcome outcome = resolve(outage, 1, "電話で提供元に確認し、原本が後から届く予定と分かった");

        UUID id = reconciliations.findByOutage(outage.id()).orElseThrow().id();
        assertThat(outcome).isEqualTo(new Done(id));
        ReconciliationDiscrepancy found = reconciliations.discrepanciesOf(id).get(0);
        assertThat(found.resolution()).isEqualTo("電話で提供元に確認し、原本が後から届く予定と分かった");
        assertThat(found.resolvedBy()).isEqualTo(STEWARD_ID);
        assertThat(found.resolvedAt()).isEqualTo(NOW);
    }

    @Test
    void 差異の対応を断る場合() {
        Outage outage = startedWithOneDiscrepancy(0);

        assertThat(resolve(outage, 99, "対応")).isEqualTo(new Refused(Refusal.DISCREPANCY_NOT_FOUND));
        assertThat(resolve(outage, 1, "  ")).isEqualTo(new Refused(Refusal.RESOLUTION_BLANK));
        assertThat(resolve(outage, 1, null)).isEqualTo(new Refused(Refusal.RESOLUTION_BLANK));
        assertThat(resolve(outage, 1, "あ".repeat(4001))).isEqualTo(new Refused(Refusal.RESOLUTION_TOO_LONG));
        assertThat(resolve(outage, 1, "あ".repeat(4000))).isInstanceOf(Done.class);
        assertThat(resolve(outage, 1, "もう一度")).isEqualTo(new Refused(Refusal.ALREADY_RESOLVED));
    }

    @Test
    void 照合を始めていない停止とない停止と役割のない人の対応は断る() {
        Outage outage = endedOutage();

        assertThat(resolve(outage, 1, "対応")).isEqualTo(new Refused(Refusal.NOT_STARTED));
        assertThat(service.resolve(STEWARD, new ResolveDiscrepancyCommand(UUID.randomUUID(), 1, "対応")))
                .isEqualTo(new Refused(Refusal.NOT_FOUND));
        assertThat(service.resolve(
                        actor(UUID.randomUUID(), Role.TRACKING_MANAGER),
                        new ResolveDiscrepancyCommand(outage.id(), 1, "対応")))
                .isEqualTo(new NotPermitted());
    }

    @Test
    void 差異の確認が始まった後は照合を作り直せない() {
        Outage outage = startedWithOneDiscrepancy(0);
        resolve(outage, 1, "対応");

        assertThat(service.start(STEWARD, new StartReconciliationCommand(outage.id(), 5)))
                .isEqualTo(new Refused(Refusal.CONFIRMATION_STARTED));
        assertThat(reconciliations.findByOutage(outage.id()).orElseThrow().expectedCount())
                .isZero();
    }

    @Test
    void 件数が一致して全差異に対応があれば完了し完了時刻と確認者が残る() {
        Outage outage = startedWithOneDiscrepancy(0);
        resolve(outage, 1, "対応");

        ReconciliationOutcome outcome = complete(outage);

        RecoveryReconciliation saved = reconciliations.findByOutage(outage.id()).orElseThrow();
        assertThat(outcome).isEqualTo(new Done(saved.id()));
        assertThat(saved.status()).isEqualTo(ReconciliationStatus.COMPLETED);
        assertThat(saved.confirmedBy()).isEqualTo(STEWARD_ID);
        assertThat(saved.completedAt()).isEqualTo(NOW);
    }

    @Test
    void 差異がなく件数が一致していればそのまま完了できる() {
        Outage outage = endedOutage();
        service.start(STEWARD, new StartReconciliationCommand(outage.id(), 0));

        assertThat(complete(outage)).isInstanceOf(Done.class);
        assertThat(reconciliations.findByOutage(outage.id()).orElseThrow().status())
                .isEqualTo(ReconciliationStatus.COMPLETED);
    }

    @Test
    void 未対応の差異があれば完了を断る() {
        Outage outage = startedWithOneDiscrepancy(0);

        assertThat(complete(outage)).isEqualTo(new Refused(Refusal.UNRESOLVED_DISCREPANCIES));
        assertThat(reconciliations.findByOutage(outage.id()).orElseThrow().status())
                .isEqualTo(ReconciliationStatus.IN_PROGRESS);
    }

    @Test
    void 件数が一致しなければ対応が済んでいても完了を断る() {
        Outage outage = startedWithOneDiscrepancy(7);
        resolve(outage, 1, "対応");

        assertThat(complete(outage)).isEqualTo(new Refused(Refusal.COUNTS_MISMATCH));
        assertThat(reconciliations.findByOutage(outage.id()).orElseThrow().status())
                .isEqualTo(ReconciliationStatus.IN_PROGRESS);
    }

    @Test
    void 完了の断りと完了済みの再操作() {
        Outage outage = endedOutage();

        assertThat(complete(outage)).isEqualTo(new Refused(Refusal.NOT_STARTED));
        assertThat(service.complete(STEWARD, new CompleteReconciliationCommand(UUID.randomUUID())))
                .isEqualTo(new Refused(Refusal.NOT_FOUND));
        assertThat(service.complete(
                        actor(UUID.randomUUID(), Role.TRACKING_MANAGER),
                        new CompleteReconciliationCommand(outage.id())))
                .isEqualTo(new NotPermitted());
        service.start(STEWARD, new StartReconciliationCommand(outage.id(), 0));
        complete(outage);

        assertThat(complete(outage)).isEqualTo(new Refused(Refusal.ALREADY_COMPLETED));
        assertThat(resolve(outage, 1, "対応")).isEqualTo(new Refused(Refusal.ALREADY_COMPLETED));
    }
}
