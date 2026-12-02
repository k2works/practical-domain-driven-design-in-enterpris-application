package com.example.cargotracker.externaldata.application.internal.queryservices;

import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualDifferenceKind;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 復旧照合の表示（S-18 の詳細。Bolt 78、US-15 AC3）。分類別の件数、受信件数と期待する件数、結びつけられない件数、手動情報との差異を示す。
 *
 * @param id 復旧照合 ID
 * @param status 状態
 * @param expectedCount 期待する件数
 * @param receivedCount 受信件数
 * @param adoptedCount 採用の数
 * @param duplicateCount 重複の数
 * @param quarantinedCount 隔離の数
 * @param discrepancyCount 差異の数
 * @param unattributableCount 停止期間に結びつけられない数
 * @param startedAt 照合を始めた時刻
 * @param differences 手動情報との差異（番号の順）
 * @param completedAt 完了の時刻（完了まで空。確認者の名前は出さない。Bolt 79）
 */
public record ReconciliationView(
        UUID id,
        ReconciliationStatus status,
        int expectedCount,
        int receivedCount,
        int adoptedCount,
        int duplicateCount,
        int quarantinedCount,
        int discrepancyCount,
        int unattributableCount,
        Instant startedAt,
        List<Difference> differences,
        Instant completedAt) {

    public ReconciliationView {
        differences = List.copyOf(differences);
    }

    /** 完了の時刻のない（照合中の）表示。 */
    public ReconciliationView(
            UUID id,
            ReconciliationStatus status,
            int expectedCount,
            int receivedCount,
            int adoptedCount,
            int duplicateCount,
            int quarantinedCount,
            int discrepancyCount,
            int unattributableCount,
            Instant startedAt,
            List<Difference> differences) {
        this(
                id,
                status,
                expectedCount,
                receivedCount,
                adoptedCount,
                duplicateCount,
                quarantinedCount,
                discrepancyCount,
                unattributableCount,
                startedAt,
                differences,
                null);
    }

    /** 差異の確認が始まっているか（対応を記録した差異がある。始まると作り直せない）。 */
    public boolean confirmationStarted() {
        return differences.stream().anyMatch(Difference::resolved);
    }

    /** 受信件数と期待する件数が一致しているか。 */
    public boolean countsMatch() {
        return receivedCount == expectedCount;
    }

    /** 照合中か（照合中だけ作り直せる）。 */
    public boolean inProgress() {
        return status == ReconciliationStatus.IN_PROGRESS;
    }

    /**
     * 手動情報との差異の 1 行。
     *
     * @param no 差異の番号
     * @param kind 差異の種類
     * @param description 差異の説明
     * @param resolution 対応の記録（未対応は空）
     * @param resolvedAt 対応を記録した時刻（未対応は空。記録した人の名前は出さない）
     */
    public record Difference(
            int no, ManualDifferenceKind kind, String description, String resolution, Instant resolvedAt) {

        /** 未対応の差異。 */
        public Difference(int no, ManualDifferenceKind kind, String description) {
            this(no, kind, description, null, null);
        }

        /** 対応を記録済みか。 */
        public boolean resolved() {
            return resolution != null;
        }
    }
}
