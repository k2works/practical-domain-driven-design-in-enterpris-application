package com.example.cargotracker.identity.domain.model.aggregates;

import com.example.cargotracker.shared.domain.CompanyId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 参照許可のリポジトリ（送信ポート。US-19。W14 の Bolt 90）。実装は infrastructure に置く。
 */
public interface AccessGrantRepository {

    /** 同じ予約・荷受人企業の、招待中か受諾済みの許可（重複の確認。IA-INV-05）。なければ空。 */
    Optional<AccessGrant> findOpen(UUID bookingId, CompanyId consigneeCompanyId);

    /** 同じ予約・荷受人企業の、取り消された許可のうち最新のもの（取消し後の照会の試行を、その許可として記録する。US-10 AC4）。なければ空。 */
    Optional<AccessGrant> findLatestRevoked(UUID bookingId, CompanyId consigneeCompanyId);

    /** 許可の ID から引く（受諾の画面）。なければ空。 */
    Optional<AccessGrant> findById(UUID id);

    /** 荷受人企業の、招待中か受諾済みの許可（受諾の一覧）。招待の新しい順。 */
    List<AccessGrant> findOpenByConsigneeCompany(CompanyId consigneeCompanyId);

    /**
     * 招待を追加する。
     *
     * @throws DuplicateAccessGrantException 同じ予約・荷受人に開いた許可がすでにある（並行した招待。部分一意索引が守る）
     */
    void add(AccessGrant grant);

    /**
     * 許可の状態を更新する（期限切れ・受諾）。
     *
     * @param expectedVersion 読んだときの版
     * @return 更新したら true。版が違えば false
     */
    boolean update(AccessGrant grant, long expectedVersion);
}
