package com.example.cargotracker.externaldata.domain.model.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntry;
import com.example.cargotracker.externaldata.domain.model.aggregates.ReceivedRecord;
import com.example.cargotracker.externaldata.domain.model.rules.ReconciliationRule.Finding;
import com.example.cargotracker.externaldata.domain.model.rules.ReconciliationRule.Result;
import com.example.cargotracker.externaldata.domain.model.valueobjects.Classification;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualDifferenceKind;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PayloadHash;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PayloadObjectKey;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PhysicalLineRange;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ReceivedValue;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 復旧照合の規則（Bolt 78、US-15 AC3、CP-78-2・CP-78-3）。分類別の件数、物理行の合計、手動情報との差異を確かめる。 */
class ReconciliationRuleTest {

    private static final Instant AT = Instant.parse("2026-12-01T05:00:00Z");
    private static final String VOYAGE = "VOYAGE";

    private static ReceivedRecord received(
            Classification classification, String key, String summary, Instant acquiredAt) {
        return received(classification, key, summary, acquiredAt, new PhysicalLineRange(2, 2));
    }

    private static ReceivedRecord received(
            Classification classification, String key, String summary, Instant acquiredAt, PhysicalLineRange range) {
        return new ReceivedRecord(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                PayloadHash.of(new byte[] {1}),
                PayloadObjectKey.newRecordPayload(),
                acquiredAt,
                classification,
                null,
                AT,
                range,
                new ReceivedValue(key, summary));
    }

    private static ManualEntry entry(ManualEntryTargetType type, String key, String value) {
        return entryAt(AT, type, key, value);
    }

    private static ManualEntry entryAt(Instant enteredAt, ManualEntryTargetType type, String key, String value) {
        return new ManualEntry(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "電話",
                UUID.randomUUID(),
                enteredAt,
                true,
                type,
                key,
                value);
    }

    @Test
    void 分類別の件数は受信記録の数で数える() {
        List<ReceivedRecord> records = List.of(
                received(Classification.ADOPTED, "V1", "a", AT),
                received(Classification.ADOPTED, "V2", "b", AT),
                received(Classification.DUPLICATE, "V1", "a", AT),
                received(Classification.QUARANTINED, "V3", "c", AT),
                received(Classification.DISCREPANCY, "V4", "d", AT));

        Result result = ReconciliationRule.reconcile(VOYAGE, records, List.of());

        assertThat(result.adopted()).isEqualTo(2);
        assertThat(result.duplicate()).isEqualTo(1);
        assertThat(result.quarantined()).isEqualTo(1);
        assertThat(result.discrepancy()).isEqualTo(1);
    }

    @Test
    void 受信件数は物理データ行の合計で行の範囲のない記録は1と数える() {
        List<ReceivedRecord> records = List.of(
                received(Classification.ADOPTED, "V1", "a", AT, new PhysicalLineRange(2, 4)),
                received(Classification.ADOPTED, "V2", "b", AT, new PhysicalLineRange(5, 5)),
                received(Classification.ADOPTED, "V3", "c", AT, null));

        Result result = ReconciliationRule.reconcile(VOYAGE, records, List.of());

        assertThat(result.receivedLineCount()).isEqualTo(5);
    }

    @Test
    void 記録も手動情報もなければ全部0で差異はない() {
        Result result = ReconciliationRule.reconcile(VOYAGE, List.of(), List.of());

        assertThat(result.adopted() + result.duplicate() + result.quarantined() + result.discrepancy())
                .isZero();
        assertThat(result.receivedLineCount()).isZero();
        assertThat(result.findings()).isEmpty();
    }

    @Test
    void 対応する採用の原本がない手動情報は原本なしの差異になる() {
        ManualEntry manual = entry(ManualEntryTargetType.VOYAGE, "V9", "JPTYO を出港");

        Result result = ReconciliationRule.reconcile(
                VOYAGE, List.of(received(Classification.ADOPTED, "V1", "a", AT)), List.of(manual));

        assertThat(result.findings()).hasSize(1);
        Finding finding = result.findings().get(0);
        assertThat(finding.kind()).isEqualTo(ManualDifferenceKind.NO_ORIGINAL);
        assertThat(finding.entry()).isEqualTo(manual);
        assertThat(finding.original()).isNull();
        assertThat(finding.description()).contains("V9").contains("JPTYO を出港");
    }

    @Test
    void 対応する原本の内容が違えば内容の違いの差異になり同じなら差異にしない() {
        ReceivedRecord original = received(Classification.ADOPTED, "V1", "JPTYO を出港", AT);

        Result differs = ReconciliationRule.reconcile(
                VOYAGE, List.of(original), List.of(entry(ManualEntryTargetType.VOYAGE, "V1", "JPYOK を出港")));
        Result same = ReconciliationRule.reconcile(
                VOYAGE, List.of(original), List.of(entry(ManualEntryTargetType.VOYAGE, "V1", "JPTYO を出港")));

        assertThat(differs.findings()).hasSize(1);
        assertThat(differs.findings().get(0).kind()).isEqualTo(ManualDifferenceKind.VALUE_DIFFERS);
        assertThat(differs.findings().get(0).original()).isEqualTo(original);
        assertThat(differs.findings().get(0).description())
                .contains("JPYOK を出港")
                .contains("JPTYO を出港");
        assertThat(same.findings()).isEmpty();
    }

    @Test
    void 採用でない原本は手動情報の相手にならない() {
        List<ReceivedRecord> records = List.of(
                received(Classification.DUPLICATE, "V1", "JPTYO を出港", AT),
                received(Classification.QUARANTINED, "V1", "JPTYO を出港", AT));

        Result result = ReconciliationRule.reconcile(
                VOYAGE, records, List.of(entry(ManualEntryTargetType.VOYAGE, "V1", "JPTYO を出港")));

        assertThat(result.findings()).extracting(Finding::kind).containsExactly(ManualDifferenceKind.NO_ORIGINAL);
    }

    @Test
    void 複数の採用の原本があれば取得時刻が新しい原本と比べる() {
        ReceivedRecord older = received(Classification.ADOPTED, "V1", "古い内容", AT);
        ReceivedRecord newer = received(Classification.ADOPTED, "V1", "新しい内容", AT.plusSeconds(60));

        Result result = ReconciliationRule.reconcile(
                VOYAGE, List.of(older, newer), List.of(entry(ManualEntryTargetType.VOYAGE, "V1", "新しい内容")));

        assertThat(result.findings()).isEmpty();
    }

    @Test
    void 情報源の原本種別と対象の種類が違う手動情報は原本なしになる() {
        ReceivedRecord original = received(Classification.ADOPTED, "CTABCDEFGH2345", "集荷", AT);

        Result result = ReconciliationRule.reconcile(
                VOYAGE, List.of(original), List.of(entry(ManualEntryTargetType.MILESTONE, "CTABCDEFGH2345", "集荷")));

        assertThat(result.findings()).extracting(Finding::kind).containsExactly(ManualDifferenceKind.NO_ORIGINAL);
    }

    @Test
    void 差異は手動情報の入力の古い順に並び説明は4000文字に収める() {
        ManualEntry later = entryAt(AT.plusSeconds(120), ManualEntryTargetType.VOYAGE, "V2", "x".repeat(4000));
        ManualEntry earlier = entry(ManualEntryTargetType.VOYAGE, "V1", "a");

        Result result = ReconciliationRule.reconcile(VOYAGE, List.of(), List.of(later, earlier));

        assertThat(result.findings())
                .extracting(finding -> finding.entry().targetKey())
                .containsExactly("V1", "V2");
        assertThat(result.findings()
                        .get(1)
                        .description()
                        .codePointCount(
                                0, result.findings().get(1).description().length()))
                .isLessThanOrEqualTo(4000);
    }
}
