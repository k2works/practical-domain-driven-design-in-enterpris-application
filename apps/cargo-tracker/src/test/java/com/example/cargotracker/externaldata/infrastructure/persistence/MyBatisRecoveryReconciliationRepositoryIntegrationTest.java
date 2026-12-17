package com.example.cargotracker.externaldata.infrastructure.persistence;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliationRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliationRepositoryContract;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** 復旧照合のリポジトリを PostgreSQL 18 で確かめる（Bolt 78、CP-78-1）。契約を継ぐ。 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MyBatisRecoveryReconciliationRepositoryIntegrationTest extends RecoveryReconciliationRepositoryContract {

    @Autowired
    OutageRepository outages;

    @Autowired
    ManualEntryRepository entries;

    @Autowired
    RecoveryReconciliationRepository reconciliations;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SqlSessionTemplate sqlSession;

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
        jdbc.update(
                "INSERT INTO external_data.data_source (id, provider, record_type, approval_status, version)"
                        + " VALUES (?, ?, ?, ?, 0)",
                source.id(),
                source.provider(),
                source.recordType(),
                source.approvalStatus().name());
        sqlSession.clearCache();
    }

    private java.util.UUID endedOutageId() {
        DataSource source = new DataSource(
                java.util.UUID.randomUUID(),
                "提供元 " + java.util.UUID.randomUUID(),
                "VOYAGE",
                DataSource.ApprovalStatus.APPROVED);
        given(source);
        java.time.Instant start = java.time.Instant.parse("2026-12-01T00:00:00Z");
        com.example.cargotracker.externaldata.domain.model.aggregates.Outage open =
                com.example.cargotracker.externaldata.domain.model.aggregates.Outage.start(
                        java.util.UUID.randomUUID(), source.id(), start, java.util.UUID.randomUUID());
        outages.add(open);
        outages.end(open.end(java.util.UUID.randomUUID(), start.plusSeconds(60)));
        return open.id();
    }

    private static com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliation
            reconciliationOf(
                    java.util.UUID outageId,
                    com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus status) {
        boolean completed = status
                == com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus.COMPLETED;
        java.time.Instant now = java.time.Instant.parse("2026-12-02T03:00:00Z");
        return new com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliation(
                java.util.UUID.randomUUID(),
                outageId,
                status,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                java.util.UUID.randomUUID(),
                now,
                completed ? java.util.UUID.randomUUID() : null,
                completed ? now : null);
    }

    @org.junit.jupiter.api.Test
    void 同じ停止期間の復旧照合は2つ書けない() {
        java.util.UUID outageId = endedOutageId();
        reconciliations.add(
                reconciliationOf(
                        outageId,
                        com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus
                                .IN_PROGRESS),
                java.util.List.of());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> reconciliations.add(
                        reconciliationOf(
                                outageId,
                                com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus
                                        .IN_PROGRESS),
                        java.util.List.of()))
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    }

    @org.junit.jupiter.api.Test
    void 完了の状態は確認した人と完了の時刻が揃わなければ書けない() {
        java.util.UUID outageId = endedOutageId();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO external_data.recovery_reconciliation (id, outage_id, status, expected_count,"
                                + " received_count, adopted_count, duplicate_count, quarantined_count,"
                                + " discrepancy_count, unattributable_count, started_by, started_at)"
                                + " VALUES (?, ?, 'COMPLETED', 0, 0, 0, 0, 0, 0, 0, ?, now())",
                        java.util.UUID.randomUUID(),
                        outageId,
                        java.util.UUID.randomUUID()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
