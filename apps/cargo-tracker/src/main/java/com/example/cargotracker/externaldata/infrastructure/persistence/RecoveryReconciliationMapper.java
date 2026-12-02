package com.example.cargotracker.externaldata.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 復旧照合の MyBatis マッパー（Bolt 78）。SQL は同じパッケージの RecoveryReconciliationMapper.xml に置く。 */
@Mapper
public interface RecoveryReconciliationMapper {

    void insert(RecoveryReconciliationRow row);

    void insertDiscrepancy(ReconciliationDiscrepancyRow row);

    Optional<RecoveryReconciliationRow> selectByOutage(@Param("outageId") UUID outageId);

    List<ReconciliationDiscrepancyRow> selectDiscrepancies(@Param("reconciliationId") UUID reconciliationId);

    /** 停止期間の復旧照合の差異を消す（作り直しの前）。 */
    void deleteDiscrepanciesByOutage(@Param("outageId") UUID outageId);

    void deleteByOutage(@Param("outageId") UUID outageId);
}
