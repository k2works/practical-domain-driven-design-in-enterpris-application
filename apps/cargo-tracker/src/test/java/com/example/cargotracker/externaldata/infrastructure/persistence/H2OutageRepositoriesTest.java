package com.example.cargotracker.externaldata.infrastructure.persistence;

import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepositoriesContract;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepository;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * 停止期間と手動情報のリポジトリの契約を、ローカル起動と同じ dev プロファイルの H2 で確かめる（Bolt 77）。PostgreSQL の共通の構文で動くこと（ADR-007）。
 * 続いている停止を 1 件にする部分一意索引は PostgreSQL だけなので、H2 では集約の規則（サービスの確認）で守る。H2 は 2 件目を足せてしまうので、
 * 契約のうち 2 件目の拒否はこのクラスでは確かめない。
 */
@SpringBootTest
@ActiveProfiles("dev")
class H2OutageRepositoriesTest extends OutageRepositoriesContract {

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

    /** H2 に部分一意索引はない。2 件目の拒否は PostgreSQL の結合テストが確かめる。 */
    @Override
    protected boolean enforcesSingleOpenOutage() {
        return false;
    }
}
