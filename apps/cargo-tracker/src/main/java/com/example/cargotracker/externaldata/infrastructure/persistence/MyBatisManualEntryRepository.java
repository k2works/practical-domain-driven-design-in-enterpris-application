package com.example.cargotracker.externaldata.infrastructure.persistence;

import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntry;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** 手動情報のリポジトリの MyBatis 実装（Bolt 77）。追記専用なので、追加と照会だけを持つ。 */
@Repository
public class MyBatisManualEntryRepository implements ManualEntryRepository {

    private final ManualEntryMapper mapper;

    public MyBatisManualEntryRepository(ManualEntryMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void add(ManualEntry entry) {
        mapper.insert(new ManualEntryRow(
                entry.id(),
                entry.dataSourceId(),
                entry.outageId(),
                entry.sourceRef(),
                entry.enteredBy(),
                entry.enteredAt().atOffset(ZoneOffset.UTC),
                entry.provisional(),
                entry.targetType().name(),
                entry.targetKey(),
                entry.valueSummary()));
    }

    @Override
    public Optional<ManualEntry> findById(UUID id) {
        return mapper.selectById(id).map(MyBatisManualEntryRepository::toDomain);
    }

    @Override
    public List<ManualEntry> findByOutage(UUID outageId) {
        return mapper.selectByOutage(outageId).stream()
                .map(MyBatisManualEntryRepository::toDomain)
                .toList();
    }

    private static ManualEntry toDomain(ManualEntryRow row) {
        return new ManualEntry(
                row.id(),
                row.dataSourceId(),
                row.outageId(),
                row.sourceRef(),
                row.enteredBy(),
                row.enteredAt().toInstant(),
                row.provisional(),
                ManualEntryTargetType.valueOf(row.targetType()),
                row.targetKey(),
                row.valueSummary());
    }
}
