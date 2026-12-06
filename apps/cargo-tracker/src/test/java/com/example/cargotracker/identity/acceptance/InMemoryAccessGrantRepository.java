package com.example.cargotracker.identity.acceptance;

import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyUserDirectory;
import com.example.cargotracker.identity.domain.model.aggregates.DuplicateAccessGrantException;
import com.example.cargotracker.shared.domain.CompanyId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 参照許可と、企業の利用者の有無のメモリ上の代役（業務ルール層の受入シナリオ。US-19。W14 の Bolt 90）。開いた許可の重複は、PostgreSQL の
 * 部分一意索引と同じく {@link DuplicateAccessGrantException} で弾く。
 */
public final class InMemoryAccessGrantRepository implements AccessGrantRepository, CompanyUserDirectory {

    private final List<AccessGrant> grants = new ArrayList<>();
    private final Set<CompanyId> companiesWithUsers = new HashSet<>();

    @Override
    public Optional<AccessGrant> findOpen(UUID bookingId, CompanyId consigneeCompanyId) {
        return grants.stream()
                .filter(grant -> grant.bookingId().equals(bookingId))
                .filter(grant -> grant.consigneeCompanyId().equals(consigneeCompanyId))
                .filter(grant -> grant.status().isOpen())
                .findFirst();
    }

    @Override
    public void add(AccessGrant grant) {
        if (findOpen(grant.bookingId(), grant.consigneeCompanyId()).isPresent()) {
            throw new DuplicateAccessGrantException("同じ予約・荷受人に開いた参照許可がある", null);
        }
        grants.add(grant);
    }

    @Override
    public boolean update(AccessGrant grant, long expectedVersion) {
        return grants.stream().anyMatch(each -> each.id().equals(grant.id()));
    }

    @Override
    public boolean hasActiveUser(CompanyId company) {
        return companiesWithUsers.contains(company);
    }

    /** 企業に利用者がいる状態にする。 */
    public void registerUserIn(CompanyId company) {
        companiesWithUsers.add(company);
    }

    /** 予約・荷受人企業の許可（状態を問わない）。 */
    public List<AccessGrant> all(UUID bookingId, CompanyId consigneeCompanyId) {
        return grants.stream()
                .filter(grant -> grant.bookingId().equals(bookingId))
                .filter(grant -> grant.consigneeCompanyId().equals(consigneeCompanyId))
                .toList();
    }

    public void clear() {
        grants.clear();
        companiesWithUsers.clear();
    }
}
