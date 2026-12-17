package com.example.cargotracker.externaldata.domain.model.aggregates;

/** 復旧照合のメモリ実装が契約を満たすこと（Bolt 78）。 */
class InMemoryRecoveryReconciliationRepositoryTest extends RecoveryReconciliationRepositoryContract {

    private final InMemoryOutageRepository outages = new InMemoryOutageRepository();
    private final InMemoryManualEntryRepository entries = new InMemoryManualEntryRepository();
    private final InMemoryRecoveryReconciliationRepository reconciliations =
            new InMemoryRecoveryReconciliationRepository();

    @Override
    protected OutageRepository outages() {
        return outages;
    }

    @Override
    protected ManualEntryRepository entries() {
        return entries;
    }

    @Override
    protected RecoveryReconciliationRepository reconciliations() {
        return reconciliations;
    }

    @Override
    protected void given(DataSource source) {
        // メモリの実装は情報源への外部キーを持たない
    }
}
