package com.example.cargotracker.externaldata.domain.model.aggregates;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 手動情報のリポジトリ。追記だけで、修正も削除もしない（Bolt 77、US-15 AC1、BR-08）。 */
public interface ManualEntryRepository {

    /** 手動情報を追加する。 */
    void add(ManualEntry entry);

    /** ID で手動情報を引く。ないときは空。 */
    Optional<ManualEntry> findById(UUID id);

    /** 停止の手動情報を入力の新しい順に返す。 */
    List<ManualEntry> findByOutage(UUID outageId);
}
