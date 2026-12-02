package com.example.cargotracker.externaldata.domain.model.aggregates;

import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualDifferenceKind;
import com.example.cargotracker.shared.annotation.ddd.Entity;
import java.util.Objects;
import java.util.UUID;

/**
 * 手動情報との差異。復旧照合で、手動情報と受信した採用の原本を突き合わせて見つかった差異 1 件（Bolt 78、US-15 AC3、CP-78-3）。受信記録の分類の
 * 差異とは別の語。差異の確認（解消の記録）は Bolt 79 で足す。
 *
 * @param reconciliationId 復旧照合 ID
 * @param discrepancyNo 差異の番号（復旧照合の中で 1 から）
 * @param manualEntryId 手動情報 ID
 * @param receivedRecordId 突き合わせた原本の受信記録 ID（原本がないときは空）
 * @param kind 種類
 * @param description 差異の説明（4000 文字まで）
 */
@Entity
public record ReconciliationDiscrepancy(
        UUID reconciliationId,
        int discrepancyNo,
        UUID manualEntryId,
        UUID receivedRecordId,
        ManualDifferenceKind kind,
        String description) {

    public static final int DESCRIPTION_MAX_LENGTH = 4000;

    public ReconciliationDiscrepancy {
        Objects.requireNonNull(reconciliationId, "reconciliationId");
        Objects.requireNonNull(manualEntryId, "manualEntryId");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(description, "description");
        if (discrepancyNo < 1) {
            throw new IllegalArgumentException("差異の番号は 1 以上: " + discrepancyNo);
        }
        if ((kind == ManualDifferenceKind.NO_ORIGINAL) != (receivedRecordId == null)) {
            throw new IllegalArgumentException("原本なしの差異だけが受信記録を持たない: " + kind);
        }
        if (description.codePointCount(0, description.length()) > DESCRIPTION_MAX_LENGTH) {
            throw new IllegalArgumentException("差異の説明は " + DESCRIPTION_MAX_LENGTH + " 文字まで");
        }
    }
}
