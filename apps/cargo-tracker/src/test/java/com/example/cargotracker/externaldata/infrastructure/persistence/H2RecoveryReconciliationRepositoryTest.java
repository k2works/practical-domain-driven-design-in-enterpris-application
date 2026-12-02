package com.example.cargotracker.externaldata.infrastructure.persistence;

import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliationRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.RecoveryReconciliationRepositoryContract;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** 復旧照合のリポジトリの契約を、ローカル起動と同じ dev プロファイルの H2 で確かめる（Bolt 78）。 */
@SpringBootTest
@ActiveProfiles("dev")
class H2RecoveryReconciliationRepositoryTest extends RecoveryReconciliationRepositoryContract {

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
}
