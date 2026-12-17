package com.example.cargotracker.externaldata.domain.model.aggregates;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** メモリ上の手動情報のリポジトリ（テスト用。Bolt 77）。 */
public class InMemoryManualEntryRepository implements ManualEntryRepository {

    private final Map<UUID, ManualEntry> entries = new ConcurrentHashMap<>();

    /** シナリオの開始時に消す（受入シナリオ）。 */
    public void clear() {
        entries.clear();
    }

    /** 入れた手動情報のすべて（ポートの外。受入シナリオが数える）。 */
    public List<ManualEntry> all() {
        return List.copyOf(entries.values());
    }

    @Override
    public void add(ManualEntry entry) {
        Objects.requireNonNull(entry, "entry");
        entries.put(entry.id(), entry);
    }

    @Override
    public Optional<ManualEntry> findById(UUID id) {
        return Optional.ofNullable(entries.get(id));
    }

    @Override
    public List<ManualEntry> findByOutage(UUID outageId) {
        return entries.values().stream()
                .filter(entry -> entry.outageId().equals(outageId))
                .sorted(Comparator.comparing(ManualEntry::enteredAt).reversed().thenComparing(ManualEntry::id))
                .toList();
    }
}
