package com.example.cargotracker.externaldata.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;

/** 手動情報の MyBatis マッパー（Bolt 77）。追記専用なので、追加と照会だけを持つ。SQL は同じパッケージの ManualEntryMapper.xml に置く。 */
@Mapper
public interface ManualEntryMapper {

    void insert(ManualEntryRow row);

    Optional<ManualEntryRow> selectById(UUID id);

    List<ManualEntryRow> selectByOutage(UUID outageId);
}
