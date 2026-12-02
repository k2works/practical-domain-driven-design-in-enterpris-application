package com.example.cargotracker.externaldata.domain.model.aggregates;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** メモリ上の停止期間のリポジトリ（テスト用。Bolt 77）。行の待ちは持たない（直列のテスト）。 */
public class InMemoryOutageRepository implements OutageRepository {

    private final Map<UUID, Outage> outages = new ConcurrentHashMap<>();

    /** シナリオの開始時に消す（受入シナリオ）。 */
    public void clear() {
        outages.clear();
    }

    @Override
    public void add(Outage outage) {
        Objects.requireNonNull(outage, "outage");
        if (outage.open() && findOpenByDataSource(outage.dataSourceId()).isPresent()) {
            throw DuplicateOpenOutageException.of(outage.dataSourceId(), null);
        }
        outages.put(outage.id(), outage);
    }

    @Override
    public Optional<Outage> findById(UUID id) {
        return Optional.ofNullable(outages.get(id));
    }

    @Override
    public Optional<Outage> findByIdForUpdate(UUID id) {
        return findById(id);
    }

    @Override
    public Optional<Outage> findOpenByDataSource(UUID dataSourceId) {
        return outages.values().stream()
                .filter(outage -> outage.dataSourceId().equals(dataSourceId) && outage.open())
                .findFirst();
    }

    @Override
    public List<Outage> findAll() {
        return outages.values().stream()
                .sorted(Comparator.comparing(Outage::startedAt).reversed().thenComparing(Outage::id))
                .toList();
    }

    @Override
    public boolean end(Outage ended) {
        Outage current = outages.get(ended.id());
        if (current == null || !current.open()) {
            return false;
        }
        outages.put(ended.id(), ended);
        return true;
    }
}
