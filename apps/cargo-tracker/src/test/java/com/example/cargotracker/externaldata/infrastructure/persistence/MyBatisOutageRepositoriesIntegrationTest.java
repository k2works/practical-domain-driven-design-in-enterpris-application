package com.example.cargotracker.externaldata.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource.ApprovalStatus;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntry;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.Outage;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepositoriesContract;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepository;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 停止期間と手動情報のリポジトリを PostgreSQL 18 で確かめる（Bolt 77、CP-77-1）。契約を継ぎ、部分一意索引（続いている停止は 1 件）と、手動情報の
 * 追記専用（アプリケーション利用者から UPDATE・DELETE を外す）以外の表の制約を確かめる。テストのトランザクションは契約の {@code @Transactional}
 * で張られ、入れた行はテストの終わりにロールバックで消える。
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MyBatisOutageRepositoriesIntegrationTest extends OutageRepositoriesContract {

    @Autowired
    OutageRepository outages;

    @Autowired
    ManualEntryRepository entries;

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

    @Test
    void 復旧は開始以前の時刻では書けない() {
        UUID sourceId = UUID.randomUUID();
        given(new DataSource(sourceId, "提供元 " + sourceId, "MILESTONE", ApprovalStatus.APPROVED));
        UUID id = UUID.randomUUID();
        Instant start = Instant.parse("2026-12-02T01:00:00Z");
        outages.add(Outage.start(id, sourceId, start, UUID.randomUUID()));

        java.sql.Timestamp endedAt = java.sql.Timestamp.from(start);
        UUID endedBy = UUID.randomUUID();

        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE external_data.outage SET ended_at = ?, ended_by = ? WHERE id = ?",
                        endedAt,
                        endedBy,
                        id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 存在しない停止に手動情報を足せない() {
        UUID sourceId = UUID.randomUUID();
        given(new DataSource(sourceId, "提供元 " + sourceId, "MILESTONE", ApprovalStatus.APPROVED));
        Outage notSaved =
                Outage.start(UUID.randomUUID(), sourceId, Instant.parse("2026-12-02T01:00:00Z"), UUID.randomUUID());
        ManualEntry entry = ManualEntry.register(
                UUID.randomUUID(),
                notSaved,
                "電話",
                UUID.randomUUID(),
                Instant.parse("2026-12-02T02:00:00Z"),
                ManualEntryTargetType.VOYAGE,
                "V1",
                "内容");

        assertThatThrownBy(() -> entries.add(entry)).isInstanceOf(DataIntegrityViolationException.class);
    }
}
