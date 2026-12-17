package com.example.cargotracker.externaldata.domain.model.aggregates;

/** 停止期間と手動情報のメモリ実装が契約を満たすこと（Bolt 77）。 */
class InMemoryOutageRepositoriesTest extends OutageRepositoriesContract {

    private final InMemoryOutageRepository outages = new InMemoryOutageRepository();
    private final InMemoryManualEntryRepository entries = new InMemoryManualEntryRepository();

    @Override
    protected OutageRepository outages() {
        return outages;
    }

    @Override
    protected ManualEntryRepository entries() {
        return entries;
    }

    @Override
    protected void given(DataSource source) {
        // メモリの実装は情報源への外部キーを持たない
    }
}
