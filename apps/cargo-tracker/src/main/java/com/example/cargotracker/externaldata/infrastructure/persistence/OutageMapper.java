package com.example.cargotracker.externaldata.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 停止期間の MyBatis マッパー（Bolt 77）。SQL は同じパッケージの OutageMapper.xml に置く。 */
@Mapper
public interface OutageMapper {

    void insert(OutageRow row);

    Optional<OutageRow> selectById(UUID id);

    Optional<OutageRow> selectByIdForUpdate(UUID id);

    Optional<OutageRow> selectOpenByDataSource(UUID dataSourceId);

    List<OutageRow> selectAll();

    /** 続いている停止（復旧がない）だけを更新する。更新した行数を返す。 */
    int end(@Param("id") UUID id, @Param("endedAt") OffsetDateTime endedAt, @Param("endedBy") UUID endedBy);
}
