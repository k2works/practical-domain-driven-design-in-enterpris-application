package com.example.cargotracker.externaldata.infrastructure.persistence;

import com.example.cargotracker.externaldata.domain.model.aggregates.DuplicateOpenOutageException;
import com.example.cargotracker.externaldata.domain.model.aggregates.Outage;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 停止期間のリポジトリの MyBatis 実装（Bolt 77）。続いている停止の 2 件目（部分一意索引の違反）は {@link DuplicateOpenOutageException} に
 * 写して上げる。追加はセーブポイント（{@code NESTED}）の中で書き、違反したらセーブポイントに戻す（PostgreSQL は制約違反でトランザクションを中断する。
 * 前例 {@link MyBatisReceivedRecordDecisionRepository}）。
 */
@Repository
public class MyBatisOutageRepository implements OutageRepository {

    private final OutageMapper mapper;

    public MyBatisOutageRepository(OutageMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    @Transactional(propagation = Propagation.NESTED)
    public void add(Outage outage) {
        try {
            mapper.insert(toRow(outage));
        } catch (DuplicateKeyException e) {
            throw DuplicateOpenOutageException.of(outage.dataSourceId(), e);
        }
    }

    @Override
    public Optional<Outage> findById(UUID id) {
        return mapper.selectById(id).map(MyBatisOutageRepository::toDomain);
    }

    @Override
    public Optional<Outage> findByIdForUpdate(UUID id) {
        return mapper.selectByIdForUpdate(id).map(MyBatisOutageRepository::toDomain);
    }

    @Override
    public Optional<Outage> findOpenByDataSource(UUID dataSourceId) {
        return mapper.selectOpenByDataSource(dataSourceId).map(MyBatisOutageRepository::toDomain);
    }

    @Override
    public List<Outage> findAll() {
        return mapper.selectAll().stream()
                .map(MyBatisOutageRepository::toDomain)
                .toList();
    }

    @Override
    public boolean end(Outage ended) {
        return mapper.end(ended.id(), utc(ended.endedAt()), ended.endedBy()) == 1;
    }

    private static OutageRow toRow(Outage outage) {
        return new OutageRow(
                outage.id(),
                outage.dataSourceId(),
                utc(outage.startedAt()),
                outage.startedBy(),
                utc(outage.endedAt()),
                outage.endedBy());
    }

    private static Outage toDomain(OutageRow row) {
        return new Outage(
                row.id(),
                row.dataSourceId(),
                row.startedAt().toInstant(),
                row.startedBy(),
                row.endedAt() == null ? null : row.endedAt().toInstant(),
                row.endedBy());
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
