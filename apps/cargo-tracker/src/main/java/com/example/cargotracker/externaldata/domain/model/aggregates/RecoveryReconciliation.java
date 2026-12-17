package com.example.cargotracker.externaldata.domain.model.aggregates;

import com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus;
import com.example.cargotracker.shared.annotation.ddd.Entity;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 復旧照合。連携が復旧した停止期間の原本を分類別に数え、受信件数と期待する件数を照合し、手動情報との差異を残す（Bolt 78、US-15 AC3、BR-12）。停止期間ごとに
 * 1 つ。外部データはトランザクションスクリプト（ADR-002）で、リポジトリのポートが受け渡す record として持つ。完了にする列（確認者・完了時刻）は
 * Bolt 79 で使う。
 *
 * @param id 復旧照合 ID
 * @param outageId 停止期間 ID
 * @param status 状態
 * @param expectedCount 期待する件数（データ責任者が提供元の知らせを見て入力する）
 * @param receivedCount 受信件数（停止期間の原本の物理データ行の合計）
 * @param adoptedCount 採用の件数（受信記録の数）
 * @param duplicateCount 重複の件数（受信記録の数）
 * @param quarantinedCount 隔離の件数（受信記録の数）
 * @param discrepancyCount 差異の件数（受信記録の数）
 * @param unattributableCount 取得時刻がなく、停止期間に結びつけられない受信記録の数
 * @param startedBy 照合を始めたデータ責任者（利用者 ID）
 * @param startedAt 照合を始めた時刻
 * @param confirmedBy 照合を完了と確認したデータ責任者（完了まで空）
 * @param completedAt 完了の時刻（完了まで空）
 */
@Entity
public record RecoveryReconciliation(
        UUID id,
        UUID outageId,
        ReconciliationStatus status,
        int expectedCount,
        int receivedCount,
        int adoptedCount,
        int duplicateCount,
        int quarantinedCount,
        int discrepancyCount,
        int unattributableCount,
        UUID startedBy,
        Instant startedAt,
        UUID confirmedBy,
        Instant completedAt) {

    public RecoveryReconciliation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(outageId, "outageId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(startedBy, "startedBy");
        Objects.requireNonNull(startedAt, "startedAt");
        if (expectedCount < 0
                || receivedCount < 0
                || adoptedCount < 0
                || duplicateCount < 0
                || quarantinedCount < 0
                || discrepancyCount < 0
                || unattributableCount < 0) {
            throw new IllegalArgumentException("件数は 0 以上");
        }
        boolean completed = status == ReconciliationStatus.COMPLETED;
        if (completed != (completedAt != null) || completed != (confirmedBy != null)) {
            throw new IllegalArgumentException("完了の状態と確認者・完了時刻は一緒に持つ: " + status);
        }
    }

    /** 受信件数と期待する件数が一致しているか。 */
    public boolean countsMatch() {
        return receivedCount == expectedCount;
    }
}
