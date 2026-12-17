package com.example.cargotracker.routing.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * 再設計条件。再設計を始めたときに前の版から引き継ぐ、不適合の理由の区分（1 つ以上）と、確定の記録の候補が参照した旧情報版
 * （US-08 AC3、UC-08 の手順 2。Bolt 83）。永続化は 1 つの文字列（{@code redesign_cause}）で、形は
 * 「理由の区分を空白で区切る;旧情報版を空白で区切る」（例 {@code DEADLINE_EXCEEDED;V-201@1 V-301@1}）。
 *
 * @param reasons 不適合の理由の区分（1 つ以上で重ねない）
 * @param oldInfoVersions 参照した旧情報版（区間の順。空白を含まない）
 */
@ValueObject
public record RedesignCondition(List<RedesignReasonCode> reasons, List<String> oldInfoVersions) {

    /** 理由の区分と旧情報版の区切り。 */
    private static final String SECTION_SEPARATOR = ";";

    /** 並びの要素の区切り。 */
    private static final String ITEM_SEPARATOR = " ";

    public RedesignCondition {
        reasons = List.copyOf(reasons);
        oldInfoVersions = List.copyOf(oldInfoVersions);
        if (reasons.isEmpty()) {
            throw new IllegalArgumentException("再設計条件には不適合の理由が要ります");
        }
        if (reasons.stream().distinct().count() != reasons.size()) {
            throw new IllegalArgumentException("再設計条件の理由の区分を重ねて持てません: " + reasons);
        }
        if (oldInfoVersions.stream()
                .anyMatch(version ->
                        version.isBlank() || version.contains(ITEM_SEPARATOR) || version.contains(SECTION_SEPARATOR))) {
            throw new IllegalArgumentException("旧情報版に空白と区切りは使えません: " + oldInfoVersions);
        }
    }

    /** 永続化する文字列（{@code redesign_cause}）。 */
    public String serialize() {
        return String.join(
                        ITEM_SEPARATOR,
                        reasons.stream().map(RedesignReasonCode::name).toList())
                + SECTION_SEPARATOR
                + String.join(ITEM_SEPARATOR, oldInfoVersions);
    }

    /** 永続化した文字列から読む。 */
    public static RedesignCondition parse(String text) {
        Objects.requireNonNull(text, "text");
        int separator = text.indexOf(SECTION_SEPARATOR);
        if (separator < 0) {
            throw new IllegalArgumentException("再設計条件の形が違います: " + text);
        }
        List<RedesignReasonCode> reasons = Arrays.stream(
                        text.substring(0, separator).split(ITEM_SEPARATOR))
                .filter(item -> !item.isEmpty())
                .map(RedesignReasonCode::valueOf)
                .toList();
        List<String> oldInfoVersions = Arrays.stream(
                        text.substring(separator + 1).split(ITEM_SEPARATOR))
                .filter(item -> !item.isEmpty())
                .toList();
        return new RedesignCondition(reasons, oldInfoVersions);
    }
}
