package com.example.cargotracker.externaldata.domain.model.aggregates;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 復旧照合のリポジトリ（ポート。Bolt 78）。停止期間ごとに復旧照合は 1 つで、復旧照合と手動情報との差異を一緒に書く。照合の作り直しは、照合中の復旧照合を
 * 差異ごと消して書き直す（呼び手が停止の行を読み取って待たせた上で行う）。
 */
public interface RecoveryReconciliationRepository {

    /**
     * 復旧照合と手動情報との差異を書く。
     *
     * @param reconciliation 復旧照合
     * @param discrepancies 手動情報との差異
     */
    void add(RecoveryReconciliation reconciliation, List<ReconciliationDiscrepancy> discrepancies);

    /**
     * 停止期間の復旧照合を引く。
     *
     * @param outageId 停止期間 ID
     * @return 復旧照合（照合を始めていなければ空）
     */
    Optional<RecoveryReconciliation> findByOutage(UUID outageId);

    /**
     * 復旧照合の手動情報との差異を、差異の番号の順に返す。
     *
     * @param reconciliationId 復旧照合 ID
     * @return 差異
     */
    List<ReconciliationDiscrepancy> discrepanciesOf(UUID reconciliationId);

    /**
     * 停止期間の復旧照合を、手動情報との差異ごと消す（照合中の作り直しの前）。
     *
     * @param outageId 停止期間 ID
     */
    void deleteByOutage(UUID outageId);

    /**
     * 差異に対応を記録する（未対応のときだけ。Bolt 79）。
     *
     * @param reconciliationId 復旧照合 ID
     * @param discrepancyNo 差異の番号
     * @param resolution 対応の記録
     * @param resolvedBy 記録したデータ責任者
     * @param resolvedAt 記録した時刻
     * @return 記録できたか（番号がないか、すでに対応を記録済みなら false）
     */
    boolean resolve(
            UUID reconciliationId, int discrepancyNo, String resolution, UUID resolvedBy, java.time.Instant resolvedAt);

    /**
     * 照合中の復旧照合を完了にする（Bolt 79）。
     *
     * @param reconciliationId 復旧照合 ID
     * @param confirmedBy 確認したデータ責任者
     * @param completedAt 完了の時刻
     * @return 完了にできたか（照合中でなければ false）
     */
    boolean complete(UUID reconciliationId, UUID confirmedBy, java.time.Instant completedAt);
}
