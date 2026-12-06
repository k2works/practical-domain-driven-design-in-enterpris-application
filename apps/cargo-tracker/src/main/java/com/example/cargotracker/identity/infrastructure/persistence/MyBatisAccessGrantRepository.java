package com.example.cargotracker.identity.infrastructure.persistence;

import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyUserDirectory;
import com.example.cargotracker.identity.domain.model.aggregates.DuplicateAccessGrantException;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.CompanyUserContact;
import com.example.cargotracker.identity.domain.model.valueobjects.EmailAddress;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

/**
 * 参照許可のリポジトリと、企業の利用者の有無の MyBatis 実装（US-19。W14 の Bolt 90）。重複した招待は、部分一意索引（PostgreSQL）が
 * 弾いた一意制約違反を {@link DuplicateAccessGrantException} に変える。
 */
@Repository
public class MyBatisAccessGrantRepository implements AccessGrantRepository, CompanyUserDirectory {

    private final AccessGrantMapper mapper;

    public MyBatisAccessGrantRepository(AccessGrantMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<AccessGrant> findOpen(UUID bookingId, CompanyId consigneeCompanyId) {
        return mapper.selectOpen(bookingId, consigneeCompanyId.value()).map(MyBatisAccessGrantRepository::toAggregate);
    }

    @Override
    public Optional<AccessGrant> findLatestRevoked(UUID bookingId, CompanyId consigneeCompanyId) {
        return mapper.selectLatestRevoked(bookingId, consigneeCompanyId.value())
                .map(MyBatisAccessGrantRepository::toAggregate);
    }

    @Override
    public Optional<AccessGrant> findById(UUID id) {
        return mapper.selectById(id).map(MyBatisAccessGrantRepository::toAggregate);
    }

    @Override
    public List<AccessGrant> findOpenByConsigneeCompany(CompanyId consigneeCompanyId) {
        return mapper.selectOpenByCompany(consigneeCompanyId.value()).stream()
                .map(MyBatisAccessGrantRepository::toAggregate)
                .toList();
    }

    @Override
    public void add(AccessGrant grant) {
        try {
            mapper.insert(new AccessGrantRow(
                    grant.id(),
                    grant.bookingId(),
                    grant.consigneeCompanyId().value(),
                    grant.consigneeUserId().map(UserId::value).orElse(null),
                    grant.status().name(),
                    grant.validUntil().instant().atOffset(ZoneOffset.UTC),
                    grant.invitedBy().value(),
                    grant.invitedAt().instant().atOffset(ZoneOffset.UTC),
                    grant.acceptedAt()
                            .map(at -> at.instant().atOffset(ZoneOffset.UTC))
                            .orElse(null),
                    grant.revokedBy().map(UserId::value).orElse(null),
                    grant.revokedAt()
                            .map(at -> at.instant().atOffset(ZoneOffset.UTC))
                            .orElse(null),
                    grant.version()));
        } catch (DuplicateKeyException e) {
            throw new DuplicateAccessGrantException("同じ予約・荷受人に開いた参照許可がある", e);
        }
    }

    @Override
    public boolean update(AccessGrant grant, long expectedVersion) {
        return mapper.updateState(
                        grant.id(),
                        grant.status().name(),
                        grant.consigneeUserId().map(UserId::value).orElse(null),
                        grant.acceptedAt()
                                .map(at -> at.instant().atOffset(ZoneOffset.UTC))
                                .orElse(null),
                        grant.revokedBy().map(UserId::value).orElse(null),
                        grant.revokedAt()
                                .map(at -> at.instant().atOffset(ZoneOffset.UTC))
                                .orElse(null),
                        expectedVersion,
                        grant.version())
                == 1;
    }

    @Override
    public boolean hasActiveUser(CompanyId company) {
        return mapper.countActiveUsers(company.value()) > 0;
    }

    @Override
    public List<CompanyUserContact> activeUsers(CompanyId company) {
        return mapper.selectActiveUsers(company.value()).stream()
                .map(row -> new CompanyUserContact(new UserId(row.id()), EmailAddress.of(row.email())))
                .toList();
    }

    private static AccessGrant toAggregate(AccessGrantRow row) {
        return AccessGrant.reconstitute(
                row.id(),
                row.bookingId(),
                new CompanyId(row.consigneeCompanyId()),
                row.consigneeUserId() == null ? null : new UserId(row.consigneeUserId()),
                AccessGrantStatus.valueOf(row.status()),
                new UtcInstant(row.validUntil().toInstant()),
                new UserId(row.invitedBy()),
                new UtcInstant(row.invitedAt().toInstant()),
                row.acceptedAt() == null
                        ? null
                        : new UtcInstant(row.acceptedAt().toInstant()),
                row.revokedBy() == null ? null : new UserId(row.revokedBy()),
                row.revokedAt() == null ? null : new UtcInstant(row.revokedAt().toInstant()),
                row.version());
    }
}
