package com.example.cargotracker.identity.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 参照許可の MyBatis マッパー（US-19。W14 の Bolt 90）。SQL は同じパッケージの AccessGrantMapper.xml に置く。
 */
@Mapper
public interface AccessGrantMapper {

    void insert(AccessGrantRow row);

    /** 同じ予約・荷受人企業の、招待中か受諾済みの許可。 */
    Optional<AccessGrantRow> selectOpen(
            @Param("bookingId") UUID bookingId, @Param("consigneeCompanyId") UUID consigneeCompanyId);

    /** 同じ予約・荷受人企業の、取り消された許可のうち最新のもの。 */
    Optional<AccessGrantRow> selectLatestRevoked(
            @Param("bookingId") UUID bookingId, @Param("consigneeCompanyId") UUID consigneeCompanyId);

    Optional<AccessGrantRow> selectById(@Param("id") UUID id);

    /** 荷受人企業の、招待中か受諾済みの許可（招待の新しい順）。 */
    List<AccessGrantRow> selectOpenByCompany(@Param("consigneeCompanyId") UUID consigneeCompanyId);

    /** 状態と受諾を更新する（版が合うときだけ）。更新した行数を返す。 */
    int updateState(
            @Param("id") UUID id,
            @Param("status") String status,
            @Param("consigneeUserId") UUID consigneeUserId,
            @Param("acceptedAt") OffsetDateTime acceptedAt,
            @Param("revokedBy") UUID revokedBy,
            @Param("revokedAt") OffsetDateTime revokedAt,
            @Param("expectedVersion") long expectedVersion,
            @Param("newVersion") long newVersion);

    /** 企業が有効で、利用中の利用者が何人いるか。 */
    int countActiveUsers(@Param("companyId") UUID companyId);

    /** 企業が有効で、利用中の利用者の連絡先。 */
    List<CompanyUserRow> selectActiveUsers(@Param("companyId") UUID companyId);
}
