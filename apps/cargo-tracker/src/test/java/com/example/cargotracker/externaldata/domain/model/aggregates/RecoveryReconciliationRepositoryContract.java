package com.example.cargotracker.externaldata.domain.model.aggregates;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource.ApprovalStatus;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualDifferenceKind;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/**
 * 復旧照合のリポジトリの契約（Bolt 78、CP-78-1）。メモリ・H2・PostgreSQL が同じ振る舞いを持つことを確かめる。
 * 実装は {@link #given(DataSource)} で情報源を入れる。
 */
@Transactional
public abstract class RecoveryReconciliationRepositoryContract {

    private static final UUID STEWARD = UUID.fromString("00000000-0000-0000-0000-000000780201");
    private static final Instant START = Instant.parse("2026-12-01T00:00:00.123456Z");
    private static final Instant END = Instant.parse("2026-12-01T12:00:00.654321Z");

    protected abstract OutageRepository outages();

    protected abstract ManualEntryRepository entries();

    protected abstract RecoveryReconciliationRepository reconciliations();

    /** 情報源を入れる（外部キーの前提）。 */
    protected abstract void given(DataSource source);

    private Outage endedOutage() {
        DataSource source =
                new DataSource(UUID.randomUUID(), "契約の提供元 " + UUID.randomUUID(), "VOYAGE", ApprovalStatus.APPROVED);
        given(source);
        Outage open = Outage.start(UUID.randomUUID(), source.id(), START, STEWARD);
        outages().add(open);
        outages().end(open.end(STEWARD, END));
        return open.end(STEWARD, END);
    }

    private ManualEntry entry(Outage outage, String key) {
        ManualEntry entry = ManualEntry.register(
                UUID.randomUUID(),
                outage,
                "電話",
                STEWARD,
                END.minusSeconds(60),
                ManualEntryTargetType.VOYAGE,
                key,
                "内容 " + key);
        entries().add(entry);
        return entry;
    }

    private static RecoveryReconciliation reconciliation(Outage outage, int expected) {
        return new RecoveryReconciliation(
                UUID.randomUUID(),
                outage.id(),
                ReconciliationStatus.IN_PROGRESS,
                expected,
                7,
                3,
                2,
                1,
                1,
                4,
                STEWARD,
                Instant.parse("2026-12-02T03:00:00.123456Z"),
                null,
                null);
    }

    @Test
    void 追加した復旧照合と差異を停止期間から引ける() {
        Outage outage = endedOutage();
        ManualEntry first = entry(outage, "V1");
        ManualEntry second = entry(outage, "V2");
        RecoveryReconciliation saved = reconciliation(outage, 9);
        ReconciliationDiscrepancy noOriginal = new ReconciliationDiscrepancy(
                saved.id(), 1, first.id(), null, ManualDifferenceKind.NO_ORIGINAL, "原本がありません");

        reconciliations().add(saved, List.of(noOriginal));

        assertThat(reconciliations().findByOutage(outage.id())).contains(saved);
        assertThat(reconciliations().discrepanciesOf(saved.id())).containsExactly(noOriginal);
        assertThat(second).isNotNull();
    }

    @Test
    void ない停止期間の復旧照合は空で差異もない() {
        assertThat(reconciliations().findByOutage(UUID.randomUUID())).isEmpty();
        assertThat(reconciliations().discrepanciesOf(UUID.randomUUID())).isEmpty();
    }

    @Test
    void 差異は番号の順に返る() {
        Outage outage = endedOutage();
        ManualEntry first = entry(outage, "V1");
        ManualEntry second = entry(outage, "V2");
        RecoveryReconciliation saved = reconciliation(outage, 0);
        ReconciliationDiscrepancy one =
                new ReconciliationDiscrepancy(saved.id(), 1, first.id(), null, ManualDifferenceKind.NO_ORIGINAL, "一");
        ReconciliationDiscrepancy two =
                new ReconciliationDiscrepancy(saved.id(), 2, second.id(), null, ManualDifferenceKind.NO_ORIGINAL, "二");

        reconciliations().add(saved, List.of(two, one));

        assertThat(reconciliations().discrepanciesOf(saved.id())).containsExactly(one, two);
    }

    @Test
    void 削除すると差異ごと消え同じ停止期間の復旧照合を作り直せる() {
        Outage outage = endedOutage();
        ManualEntry first = entry(outage, "V1");
        RecoveryReconciliation saved = reconciliation(outage, 1);
        reconciliations()
                .add(
                        saved,
                        List.of(new ReconciliationDiscrepancy(
                                saved.id(), 1, first.id(), null, ManualDifferenceKind.NO_ORIGINAL, "一")));

        reconciliations().deleteByOutage(outage.id());

        assertThat(reconciliations().findByOutage(outage.id())).isEmpty();
        assertThat(reconciliations().discrepanciesOf(saved.id())).isEmpty();
        RecoveryReconciliation again = reconciliation(outage, 2);
        reconciliations().add(again, List.of());
        assertThat(reconciliations().findByOutage(outage.id())).contains(again);
    }

    @Test
    void 差異の対応を1度だけ書け記録した人と時刻が読める() {
        Outage outage = endedOutage();
        ManualEntry first = entry(outage, "V1");
        RecoveryReconciliation saved = reconciliation(outage, 0);
        reconciliations()
                .add(
                        saved,
                        List.of(new ReconciliationDiscrepancy(
                                saved.id(), 1, first.id(), null, ManualDifferenceKind.NO_ORIGINAL, "一")));
        Instant at = Instant.parse("2026-12-02T04:00:00.123456Z");

        assertThat(reconciliations().resolve(saved.id(), 1, "対応した", STEWARD, at))
                .isTrue();
        assertThat(reconciliations().resolve(saved.id(), 1, "もう一度", STEWARD, at))
                .isFalse();
        assertThat(reconciliations().resolve(saved.id(), 9, "ない番号", STEWARD, at))
                .isFalse();

        ReconciliationDiscrepancy read =
                reconciliations().discrepanciesOf(saved.id()).get(0);
        assertThat(read.resolution()).isEqualTo("対応した");
        assertThat(read.resolvedBy()).isEqualTo(STEWARD);
        assertThat(read.resolvedAt()).isEqualTo(at);
    }

    @Test
    void 照合中の復旧照合を1度だけ完了にできる() {
        Outage outage = endedOutage();
        RecoveryReconciliation saved = reconciliation(outage, 0);
        reconciliations().add(saved, List.of());
        Instant at = Instant.parse("2026-12-02T05:00:00.654321Z");

        assertThat(reconciliations().complete(saved.id(), STEWARD, at)).isTrue();
        assertThat(reconciliations().complete(saved.id(), STEWARD, at)).isFalse();

        RecoveryReconciliation read =
                reconciliations().findByOutage(outage.id()).orElseThrow();
        assertThat(read.status()).isEqualTo(ReconciliationStatus.COMPLETED);
        assertThat(read.confirmedBy()).isEqualTo(STEWARD);
        assertThat(read.completedAt()).isEqualTo(at);
    }
}
