package com.example.cargotracker.externaldata.domain.model.aggregates;

import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualDifferenceKind;
import com.example.cargotracker.shared.annotation.ddd.Entity;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 手動情報との差異。復旧照合で、手動情報と受信した採用の原本を突き合わせて見つかった差異 1 件（Bolt 78、US-15 AC3、CP-78-3）。受信記録の分類の
 * 差異とは別の語。差異の確認（対応の記録。Bolt 79）は、データ責任者が 1 件に 1 回だけ書く。
 *
 * @param reconciliationId 復旧照合 ID
 * @param discrepancyNo 差異の番号（復旧照合の中で 1 から）
 * @param manualEntryId 手動情報 ID
 * @param receivedRecordId 突き合わせた原本の受信記録 ID（原本がないときは空）
 * @param kind 種類
 * @param description 差異の説明（4000 文字まで）
 * @param resolution 対応の記録（未対応は空。Bolt 79、4000 文字まで）
 * @param resolvedBy 対応を記録したデータ責任者（未対応は空）
 * @param resolvedAt 対応を記録した時刻（未対応は空）
 */
@Entity
public record ReconciliationDiscrepancy(
        UUID reconciliationId,
        int discrepancyNo,
        UUID manualEntryId,
        UUID receivedRecordId,
        ManualDifferenceKind kind,
        String description,
        String resolution,
        UUID resolvedBy,
        Instant resolvedAt) {

    public static final int DESCRIPTION_MAX_LENGTH = 4000;

    /** 対応の記録の長さの上限（文字数）。 */
    public static final int RESOLUTION_MAX_LENGTH = 4000;

    /** 未対応の差異（見つけたばかり）。 */
    public ReconciliationDiscrepancy(
            UUID reconciliationId,
            int discrepancyNo,
            UUID manualEntryId,
            UUID receivedRecordId,
            ManualDifferenceKind kind,
            String description) {
        this(reconciliationId, discrepancyNo, manualEntryId, receivedRecordId, kind, description, null, null, null);
    }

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
        if (resolution != null && resolution.codePointCount(0, resolution.length()) > RESOLUTION_MAX_LENGTH) {
            throw new IllegalArgumentException("対応の記録は " + RESOLUTION_MAX_LENGTH + " 文字まで");
        }
        if ((resolution == null) != (resolvedBy == null) || (resolution == null) != (resolvedAt == null)) {
            throw new IllegalArgumentException("対応の記録と記録した人・時刻は一緒に持つ");
        }
    }

    /** 対応を記録済みか。 */
    public boolean resolved() {
        return resolution != null;
    }
}
