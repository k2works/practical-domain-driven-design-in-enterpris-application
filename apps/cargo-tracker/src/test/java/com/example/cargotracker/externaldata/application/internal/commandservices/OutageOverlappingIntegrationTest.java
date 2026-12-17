package com.example.cargotracker.externaldata.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.externaldata.application.internal.commands.CompleteReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commands.EndOutageCommand;
import com.example.cargotracker.externaldata.application.internal.commands.RegisterManualEntryCommand;
import com.example.cargotracker.externaldata.application.internal.commands.ResolveDiscrepancyCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartOutageCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartReconciliationCommand;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.shared.OverlappingTransactions;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 外部データの停止と復旧照合の操作が重なる場合を PostgreSQL で確かめる（W12 の C-1。Bolt 86）。復旧・手動情報の登録・照合の開始（作り直し）・
 * 差異の対応・完了は、停止の行を {@code FOR UPDATE} で押さえて直列になる。先の操作のコミットを止め、後の操作がそのロックを待つことを確かめてから
 * 先をコミットし、後の操作が先の結果を見て正しい拒否または記録で終わることを確かめる（{@link OverlappingTransactions}）。
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OutageOverlappingIntegrationTest {

    private static final AuthenticatedActor STEWARD = new AuthenticatedActor(
            new UserId(UUID.randomUUID()), new CompanyId(UUID.randomUUID()), Set.of(Role.DATA_STEWARD), "操作者", "運営会社");

    @Autowired
    OutageService outages;

    @Autowired
    ReconciliationService reconciliations;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbc;

    private UUID newApprovedSource() {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO external_data.data_source (id, provider, record_type, approval_status, version)"
                        + " VALUES (?, ?, 'VOYAGE', 'APPROVED', 0)",
                id,
                "並行テスト " + id);
        return id;
    }

    private static Instant ago(long hours) {
        return Instant.now().minus(hours, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS);
    }

    private UUID openOutage() {
        return ((OutageOutcome.Done) outages.start(STEWARD, new StartOutageCommand(newApprovedSource(), ago(3)))).id();
    }

    private void registerEntry(UUID outageId, String key) {
        assertThat(outages.registerManualEntry(
                        STEWARD,
                        new RegisterManualEntryCommand(outageId, ManualEntryTargetType.VOYAGE, key, "JPTYO を出港", "電話")))
                .isInstanceOf(OutageOutcome.Done.class);
    }

    /** 手動情報を 1 件持つ停止を終え、復旧照合を始めた状態（原本がないので差異が 1 件できる）。停止の ID を返す。 */
    private UUID reconciliationWithOneDiscrepancy() {
        UUID outageId = openOutage();
        registerEntry(outageId, "V-" + outageId.toString().substring(0, 8));
        assertThat(outages.end(STEWARD, new EndOutageCommand(outageId, ago(1)))).isInstanceOf(OutageOutcome.Done.class);
        assertThat(reconciliations.start(STEWARD, new StartReconciliationCommand(outageId, 0)))
                .isInstanceOf(ReconciliationOutcome.Done.class);
        return outageId;
    }

    private int entryCount(UUID outageId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM external_data.manual_entry WHERE outage_id = ?", Integer.class, outageId);
    }

    @Test
    void 復旧が先なら重なった手動情報の登録は停止が終わっていると拒まれ登録されない() {
        UUID outageId = openOutage();

        List<OutageOutcome> results = OverlappingTransactions.run(
                transactionTemplate,
                () -> outages.end(STEWARD, new EndOutageCommand(outageId, ago(1))),
                () -> outages.registerManualEntry(
                        STEWARD,
                        new RegisterManualEntryCommand(
                                outageId, ManualEntryTargetType.VOYAGE, "V-1", "JPTYO を出港", "電話")));

        assertThat(results.get(0)).isInstanceOf(OutageOutcome.Done.class);
        assertThat(results.get(1)).isEqualTo(new OutageOutcome.Refused(OutageOutcome.Refusal.OUTAGE_ENDED));
        assertThat(entryCount(outageId)).isZero();
    }

    @Test
    void 手動情報の登録が先なら重なった復旧は成功し登録は残る() {
        UUID outageId = openOutage();

        List<OutageOutcome> results = OverlappingTransactions.run(
                transactionTemplate,
                () -> outages.registerManualEntry(
                        STEWARD,
                        new RegisterManualEntryCommand(
                                outageId, ManualEntryTargetType.VOYAGE, "V-1", "JPTYO を出港", "電話")),
                () -> outages.end(STEWARD, new EndOutageCommand(outageId, ago(1))));

        assertThat(results).hasSize(2).allSatisfy(result -> assertThat(result).isInstanceOf(OutageOutcome.Done.class));
        assertThat(entryCount(outageId)).isEqualTo(1);
    }

    @Test
    void 同じ情報源の停止の開始が重なると1件だけ開き_もう1件はすでに開いていると拒まれる() {
        UUID sourceId = newApprovedSource();

        List<OutageOutcome> results = OverlappingTransactions.runSecondOutsideTransaction(
                transactionTemplate,
                () -> outages.start(STEWARD, new StartOutageCommand(sourceId, ago(3))),
                () -> outages.start(STEWARD, new StartOutageCommand(sourceId, ago(2))));

        assertThat(results.get(0)).isInstanceOf(OutageOutcome.Done.class);
        assertThat(results.get(1)).isEqualTo(new OutageOutcome.Refused(OutageOutcome.Refusal.ALREADY_OPEN));
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM external_data.outage WHERE data_source_id = ?", Integer.class, sourceId))
                .isEqualTo(1);
    }

    @Test
    void 差異の対応が先なら重なった作り直しは差異の確認が始まっていると拒まれ対応は消えない() {
        UUID outageId = reconciliationWithOneDiscrepancy();

        List<ReconciliationOutcome> results = OverlappingTransactions.run(
                transactionTemplate,
                () -> reconciliations.resolve(STEWARD, new ResolveDiscrepancyCommand(outageId, 1, "手動情報を確認した")),
                () -> reconciliations.start(STEWARD, new StartReconciliationCommand(outageId, 0)));

        assertThat(results.get(0)).isInstanceOf(ReconciliationOutcome.Done.class);
        assertThat(results.get(1))
                .isEqualTo(new ReconciliationOutcome.Refused(ReconciliationOutcome.Refusal.CONFIRMATION_STARTED));
        assertThat(resolvedCount(outageId)).isEqualTo(1);
    }

    @Test
    void 作り直しが先なら重なった差異の対応は作り直した差異に記録され照合は1件のまま() {
        UUID outageId = reconciliationWithOneDiscrepancy();

        List<ReconciliationOutcome> results = OverlappingTransactions.run(
                transactionTemplate,
                () -> reconciliations.start(STEWARD, new StartReconciliationCommand(outageId, 0)),
                () -> reconciliations.resolve(STEWARD, new ResolveDiscrepancyCommand(outageId, 1, "手動情報を確認した")));

        assertThat(results)
                .hasSize(2)
                .allSatisfy(result -> assertThat(result).isInstanceOf(ReconciliationOutcome.Done.class));
        assertThat(resolvedCount(outageId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM external_data.recovery_reconciliation WHERE outage_id = ?",
                        Integer.class,
                        outageId))
                .isEqualTo(1);
    }

    @Test
    void 差異の対応が先なら重なった完了は成功する() {
        UUID outageId = reconciliationWithOneDiscrepancy();

        List<ReconciliationOutcome> results = OverlappingTransactions.run(
                transactionTemplate,
                () -> reconciliations.resolve(STEWARD, new ResolveDiscrepancyCommand(outageId, 1, "手動情報を確認した")),
                () -> reconciliations.complete(STEWARD, new CompleteReconciliationCommand(outageId)));

        assertThat(results)
                .hasSize(2)
                .allSatisfy(result -> assertThat(result).isInstanceOf(ReconciliationOutcome.Done.class));
    }

    @Test
    void 完了が先なら重なった差異の対応は完了していると拒まれる() {
        UUID outageId = reconciliationWithOneDiscrepancy();
        assertThat(reconciliations.resolve(STEWARD, new ResolveDiscrepancyCommand(outageId, 1, "手動情報を確認した")))
                .isInstanceOf(ReconciliationOutcome.Done.class);

        List<ReconciliationOutcome> results = OverlappingTransactions.run(
                transactionTemplate,
                () -> reconciliations.complete(STEWARD, new CompleteReconciliationCommand(outageId)),
                () -> reconciliations.resolve(STEWARD, new ResolveDiscrepancyCommand(outageId, 1, "もう一度")));

        assertThat(results.get(0)).isInstanceOf(ReconciliationOutcome.Done.class);
        assertThat(results.get(1))
                .isEqualTo(new ReconciliationOutcome.Refused(ReconciliationOutcome.Refusal.ALREADY_COMPLETED));
    }

    private int resolvedCount(UUID outageId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM external_data.reconciliation_discrepancy d"
                        + " JOIN external_data.recovery_reconciliation r ON r.id = d.reconciliation_id"
                        + " WHERE r.outage_id = ? AND d.resolved_at IS NOT NULL",
                Integer.class,
                outageId);
    }
}
