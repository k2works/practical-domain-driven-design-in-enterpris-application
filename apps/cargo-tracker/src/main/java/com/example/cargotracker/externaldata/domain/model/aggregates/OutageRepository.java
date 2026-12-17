package com.example.cargotracker.externaldata.domain.model.aggregates;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 停止期間のリポジトリ。停止の開始と復旧の記録を受け渡すドメインのポート（Bolt 77、US-15 AC1）。同じ情報源の続いている停止は 1 件までで、
 * 2 件目の追加は {@link DuplicateOpenOutageException} にする（PostgreSQL は部分一意索引）。復旧の記録と手動情報の登録が重ならないよう、
 * 両方とも {@link #findByIdForUpdate} で行を読み取って待たせる。
 */
public interface OutageRepository {

    /** 停止を追加する。同じ情報源の続いている停止があれば {@link DuplicateOpenOutageException}。 */
    void add(Outage outage);

    /** ID で停止を引く。ないときは空。 */
    Optional<Outage> findById(UUID id);

    /** ID で停止を引き、同じトランザクションが終わるまで行を待たせる（復旧と登録の重なりを直列にする）。 */
    Optional<Outage> findByIdForUpdate(UUID id);

    /** 情報源の続いている停止を引く。ないときは空。 */
    Optional<Outage> findOpenByDataSource(UUID dataSourceId);

    /** すべての停止を開始の新しい順に返す。 */
    List<Outage> findAll();

    /** 復旧を記録した停止で、続いていた停止を更新する。続いていなければ（もう終わっていれば）false。 */
    boolean end(Outage ended);
}
