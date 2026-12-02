package com.example.cargotracker.externaldata.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.externaldata.application.internal.commands.CompleteReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commands.ResolveDiscrepancyCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome.Refusal;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome.Refused;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationService;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryIngestionRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryOutageRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryReceivedRecordRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryRecoveryReconciliationRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.Ingestion;
import com.example.cargotracker.externaldata.domain.model.aggregates.Outage;
import com.example.cargotracker.externaldata.domain.model.aggregates.ReceivedRecord;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliation;
import com.example.cargotracker.externaldata.domain.model.valueobjects.Classification;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualDifferenceKind;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PayloadHash;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PayloadObjectKey;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PhysicalLineRange;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ReceivedValue;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 復旧照合の受入シナリオのステップ（US-15 AC3、BR-12。Bolt 78）。停止は {@link OutageSteps} が記録し、ここでは一番新しい停止を照合する。届いた原本は、
 * 取込のサービスを通さず、メモリの取込と受信記録に直接足す（照合の入力は受信記録で、取込の流れは別の受入シナリオで確かめている）。
 */
public class ReconciliationSteps {

    private static final UUID STEWARD_ID = UUID.fromString("00000000-0000-0000-0000-000000780101");

    private static final AuthenticatedActor DATA_STEWARD = new AuthenticatedActor(
            new UserId(STEWARD_ID),
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000780102")),
            Set.of(Role.DATA_STEWARD),
            "データ責任者",
            "運営会社");

    private final InMemoryOutageRepository outages;
    private final InMemoryIngestionRepository ingestions;
    private final InMemoryReceivedRecordRepository receivedRecords;
    private final InMemoryRecoveryReconciliationRepository reconciliations;
    private final ReconciliationService service;

    private ReconciliationOutcome outcome;

    public ReconciliationSteps(
            InMemoryOutageRepository outages,
            InMemoryIngestionRepository ingestions,
            InMemoryReceivedRecordRepository receivedRecords,
            InMemoryRecoveryReconciliationRepository reconciliations,
            ReconciliationService service) {
        this.outages = outages;
        this.ingestions = ingestions;
        this.receivedRecords = receivedRecords;
        this.reconciliations = reconciliations;
        this.service = service;
    }

    @前提("取得時刻 {string} の{word}の原本が航海番号 {string}・内容 {string} で届いている")
    public void 原本が届いている(String acquiredAt, String classification, String voyageNumber, String value) {
        Outage outage = latestOutage();
        Ingestion ingestion = new Ingestion(
                UUID.randomUUID(),
                outage.dataSourceId(),
                PayloadObjectKey.newIngestionFile(),
                PayloadHash.of(new byte[] {2}),
                new UserId(STEWARD_ID),
                Instant.parse("2026-12-02T02:00:00Z"),
                1,
                null,
                0);
        ingestions.add(ingestion);
        receivedRecords.add(new ReceivedRecord(
                UUID.randomUUID(),
                UUID.randomUUID(),
                ingestion.id(),
                PayloadHash.of(new byte[] {1}),
                PayloadObjectKey.newRecordPayload(),
                Instant.parse(acquiredAt),
                classificationOf(classification),
                null,
                Instant.parse("2026-12-02T02:00:00Z"),
                new PhysicalLineRange(2, 2),
                new ReceivedValue(voyageNumber, value)));
    }

    @もし("データ責任者が期待する件数 {int} で復旧照合を始める")
    public void 復旧照合を始める(int expectedCount) {
        outcome = service.start(
                DATA_STEWARD, new StartReconciliationCommand(latestOutage().id(), expectedCount));
    }

    @ならば("復旧照合は照合中で、採用 {int}・重複 {int}・隔離 {int}・差異 {int} と受信件数 {int} になる")
    public void 照合中で件数が出る(int adopted, int duplicate, int quarantined, int discrepancy, int received) {
        RecoveryReconciliation saved = saved();
        assertThat(saved.status()).isEqualTo(ReconciliationStatus.IN_PROGRESS);
        assertThat(List.of(
                        saved.adoptedCount(),
                        saved.duplicateCount(),
                        saved.quarantinedCount(),
                        saved.discrepancyCount(),
                        saved.receivedCount()))
                .containsExactly(adopted, duplicate, quarantined, discrepancy, received);
        assertThat(saved.startedBy()).isEqualTo(STEWARD_ID);
    }

    @ならば("受信件数と期待する件数は一致している")
    public void 件数が一致している() {
        assertThat(saved().countsMatch()).isTrue();
    }

    @ならば("受信件数と期待する件数は一致していない")
    public void 件数が一致していない() {
        assertThat(saved().countsMatch()).isFalse();
    }

    @ならば("手動情報との差異は、原本なし {int} 件と内容の違い {int} 件である")
    public void 差異の件数(int noOriginal, int valueDiffers) {
        var found = reconciliations.discrepanciesOf(saved().id());
        assertThat(found.stream().filter(d -> d.kind() == ManualDifferenceKind.NO_ORIGINAL))
                .hasSize(noOriginal);
        assertThat(found.stream().filter(d -> d.kind() == ManualDifferenceKind.VALUE_DIFFERS))
                .hasSize(valueDiffers);
    }

    @ならば("照合は停止が続いているとして断られ、復旧照合は {int} 件である")
    public void 停止が続いていて断られる(int count) {
        assertThat(outcome).isEqualTo(new Refused(Refusal.OUTAGE_OPEN));
        assertThat(reconciliations.findByOutage(latestOutage().id()).stream().count())
                .isEqualTo(count);
    }

    // --- 差異の確認と完了（Bolt 79、US-15 AC4） ---

    @前提("データ責任者が期待する件数 {int} で復旧照合を始めている")
    public void 照合を始めている(int expectedCount) {
        復旧照合を始める(expectedCount);
        assertThat(outcome).isInstanceOf(ReconciliationOutcome.Done.class);
    }

    @もし("データ責任者が差異 {int} に対応 {string} を記録する")
    public void 差異に対応を記録する(int no, String resolution) {
        outcome = service.resolve(
                DATA_STEWARD, new ResolveDiscrepancyCommand(latestOutage().id(), no, resolution));
        assertThat(outcome).isInstanceOf(ReconciliationOutcome.Done.class);
    }

    @もし("データ責任者が復旧照合を完了する")
    public void 復旧照合を完了する() {
        outcome = service.complete(
                DATA_STEWARD, new CompleteReconciliationCommand(latestOutage().id()));
    }

    @ならば("復旧照合は完了で、確認者と完了時刻 {string} が残っている")
    public void 完了している(String completedAt) {
        assertThat(outcome).isInstanceOf(ReconciliationOutcome.Done.class);
        RecoveryReconciliation saved = saved();
        assertThat(saved.status()).isEqualTo(ReconciliationStatus.COMPLETED);
        assertThat(saved.confirmedBy()).isEqualTo(STEWARD_ID);
        assertThat(saved.completedAt()).isEqualTo(Instant.parse(completedAt));
    }

    @ならば("完了は未対応の差異があるとして断られ、復旧照合は照合中のままである")
    public void 未対応で断られる() {
        assertThat(outcome).isEqualTo(new Refused(Refusal.UNRESOLVED_DISCREPANCIES));
        assertThat(saved().status()).isEqualTo(ReconciliationStatus.IN_PROGRESS);
    }

    @ならば("完了は件数が一致しないとして断られ、復旧照合は照合中のままである")
    public void 件数不一致で断られる() {
        assertThat(outcome).isEqualTo(new Refused(Refusal.COUNTS_MISMATCH));
        assertThat(saved().status()).isEqualTo(ReconciliationStatus.IN_PROGRESS);
    }

    @ならば("照合の作り直しは差異の確認が始まっているとして断られ、期待する件数は {int} のままである")
    public void 作り直しが断られる(int expectedCount) {
        assertThat(outcome).isEqualTo(new Refused(Refusal.CONFIRMATION_STARTED));
        assertThat(saved().expectedCount()).isEqualTo(expectedCount);
    }

    private RecoveryReconciliation saved() {
        return reconciliations.findByOutage(latestOutage().id()).orElseThrow();
    }

    private Outage latestOutage() {
        return outages.findAll().get(0);
    }

    private static Classification classificationOf(String name) {
        return switch (name) {
            case "採用" -> Classification.ADOPTED;
            case "重複" -> Classification.DUPLICATE;
            case "隔離" -> Classification.QUARANTINED;
            case "差異" -> Classification.DISCREPANCY;
            default -> throw new IllegalArgumentException("未知の分類: " + name);
        };
    }
}
