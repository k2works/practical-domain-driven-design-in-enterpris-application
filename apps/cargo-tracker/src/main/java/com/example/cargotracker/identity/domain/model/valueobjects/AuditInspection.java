package com.example.cargotracker.identity.domain.model.valueobjects;

import com.example.cargotracker.shared.domain.BusinessOperationEvidence;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 監査記録の欠落の点検の結果（US-17 AC3。台帳 D-188・D-189）。業務の表にある重要操作の根拠のうち、同じ（操作、対象の番号、版）の監査記録が
 * ないものが欠落。
 *
 * @param since 点検の開始時刻。これより前の操作は点検しない
 * @param applicable 照会の期間と対象の種類が点検の範囲に重なるか
 * @param gaps 欠落（発生時刻の古い順。上限まで）
 * @param total 欠落の件数
 * @param targetTypes 点検できる対象の種類
 */
public record AuditInspection(
        UtcInstant since,
        boolean applicable,
        List<BusinessOperationEvidence> gaps,
        int total,
        Set<String> targetTypes) {

    /** 一度に示す欠落の上限。 */
    public static final int LIMIT = 100;

    public AuditInspection {
        Objects.requireNonNull(since, "since");
        gaps = List.copyOf(gaps);
        targetTypes = Set.copyOf(targetTypes);
    }

    public static AuditInspection notApplicable(UtcInstant since, Set<String> targetTypes) {
        return new AuditInspection(since, false, List.of(), 0, targetTypes);
    }

    public static AuditInspection compare(
            UtcInstant since,
            List<BusinessOperationEvidence> evidence,
            Set<RecordedOperation> recorded,
            Set<String> targetTypes) {
        List<BusinessOperationEvidence> missing = evidence.stream()
                .filter(each -> !recorded.contains(new RecordedOperation(
                        each.operation().name(), each.targetId(), Integer.toString(each.targetVersion()))))
                .sorted(Comparator.comparing((BusinessOperationEvidence each) ->
                                each.occurredAt().instant())
                        .thenComparing(BusinessOperationEvidence::targetId)
                        .thenComparing(BusinessOperationEvidence::operation)
                        .thenComparingInt(BusinessOperationEvidence::targetVersion))
                .toList();
        return new AuditInspection(since, true, missing.stream().limit(LIMIT).toList(), missing.size(), targetTypes);
    }
}
