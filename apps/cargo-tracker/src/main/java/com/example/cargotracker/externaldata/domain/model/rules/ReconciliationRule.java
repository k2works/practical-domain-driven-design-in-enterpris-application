package com.example.cargotracker.externaldata.domain.model.rules;

import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntry;
import com.example.cargotracker.externaldata.domain.model.aggregates.ReceivedRecord;
import com.example.cargotracker.externaldata.domain.model.valueobjects.Classification;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualDifferenceKind;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PhysicalLineRange;
import com.example.cargotracker.shared.annotation.ddd.DomainRule;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 復旧照合の規則（Bolt 78、US-15 AC3、BR-12、CP-78-2・CP-78-3）。停止期間の原本（受信記録）を分類別に数え、物理データ行の合計を受信件数として数え、手動情報を
 * 採用の原本と突き合わせて差異を返す純粋な関数。突き合わせは対象の種類（情報源の原本種別と同じもの）とキーが同じ、分類が採用の原本で、複数あれば取得時刻が
 * 新しいものと内容を文字列として比べる。
 */
@DomainRule
public final class ReconciliationRule {

    private static final int DESCRIPTION_MAX = 4000;

    private ReconciliationRule() {}

    /**
     * 照合の結果。
     *
     * @param adopted 採用の件数
     * @param duplicate 重複の件数
     * @param quarantined 隔離の件数
     * @param discrepancy 差異（受信記録の分類）の件数
     * @param receivedLineCount 受信件数（物理データ行の合計。行の範囲のない記録は 1）
     * @param findings 手動情報との差異（手動情報の入力の古い順）
     */
    public record Result(
            int adopted,
            int duplicate,
            int quarantined,
            int discrepancy,
            int receivedLineCount,
            List<Finding> findings) {

        public Result {
            findings = List.copyOf(findings);
        }
    }

    /**
     * 手動情報との差異 1 件。
     *
     * @param entry 手動情報
     * @param original 突き合わせた採用の原本（原本なしのときは null）
     * @param kind 種類
     * @param description 説明（4000 文字まで）
     */
    public record Finding(ManualEntry entry, ReceivedRecord original, ManualDifferenceKind kind, String description) {}

    /**
     * 停止期間の原本と手動情報を照合する。
     *
     * @param recordType 情報源の原本種別（{@code VOYAGE}・{@code MILESTONE}）
     * @param records 停止期間の原本（受信記録）
     * @param entries 停止期間の手動情報
     * @return 照合の結果
     */
    public static Result reconcile(String recordType, List<ReceivedRecord> records, List<ManualEntry> entries) {
        Map<Classification, Integer> counts = new EnumMap<>(Classification.class);
        int lines = 0;
        for (ReceivedRecord received : records) {
            counts.merge(received.classification(), 1, Integer::sum);
            PhysicalLineRange range = received.lineRange();
            lines += range == null ? 1 : range.lineCount();
        }
        List<Finding> findings = entries.stream()
                .sorted(Comparator.comparing(ManualEntry::enteredAt)
                        .thenComparing(entry -> entry.id().toString()))
                .map(entry -> findingOf(recordType, records, entry))
                .flatMap(Optional::stream)
                .toList();
        return new Result(
                counts.getOrDefault(Classification.ADOPTED, 0),
                counts.getOrDefault(Classification.DUPLICATE, 0),
                counts.getOrDefault(Classification.QUARANTINED, 0),
                counts.getOrDefault(Classification.DISCREPANCY, 0),
                lines,
                findings);
    }

    private static Optional<Finding> findingOf(String recordType, List<ReceivedRecord> records, ManualEntry entry) {
        Optional<ReceivedRecord> original = originalOf(recordType, records, entry);
        if (original.isEmpty()) {
            return Optional.of(new Finding(
                    entry,
                    null,
                    ManualDifferenceKind.NO_ORIGINAL,
                    limit("手動情報（" + entry.targetKey() + "）に対応する採用の原本がありません。手動情報の内容: " + entry.valueSummary())));
        }
        String summary = original.get().value().summary();
        if (summary.equals(entry.valueSummary())) {
            return Optional.empty();
        }
        return Optional.of(new Finding(
                entry,
                original.get(),
                ManualDifferenceKind.VALUE_DIFFERS,
                limit("手動情報（" + entry.targetKey() + "）の内容が原本と違います。手動情報: " + entry.valueSummary() + " / 原本: "
                        + summary)));
    }

    private static Optional<ReceivedRecord> originalOf(
            String recordType, List<ReceivedRecord> records, ManualEntry entry) {
        if (!entry.targetType().name().equals(recordType)) {
            return Optional.empty();
        }
        return records.stream()
                .filter(received -> received.classification() == Classification.ADOPTED)
                .filter(received -> received.value() != null)
                .filter(received -> received.value().targetKey().equals(entry.targetKey()))
                .max(Comparator.comparing(ReceivedRecord::acquiredAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(received -> received.id().toString()));
    }

    private static String limit(String text) {
        if (text.codePointCount(0, text.length()) <= DESCRIPTION_MAX) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, DESCRIPTION_MAX));
    }
}
