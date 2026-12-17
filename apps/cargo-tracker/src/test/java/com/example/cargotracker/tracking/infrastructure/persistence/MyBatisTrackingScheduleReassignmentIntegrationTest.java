package com.example.cargotracker.tracking.infrastructure.persistence;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.at;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.leg;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.domain.model.TrackingFixture;
import com.example.cargotracker.tracking.domain.model.aggregates.ConcurrentTrackingRecordUpdateException;
import com.example.cargotracker.tracking.domain.model.aggregates.ScheduleReassignmentChange;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.Schedule;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 再設計で確定した新しい経路版への追跡の予定の置き換えの保存（US-08 AC1、T-INV-10。Bolt 84-3）を PostgreSQL で確かめる。予定の区間と経路版番号と
 * 当初の到着予定と導出し直した値を 1 回の更新で書き、版を 1 進める。案件番号で追跡記録の行を押さえて読む。
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class MyBatisTrackingScheduleReassignmentIntegrationTest {

    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final UtcInstant STARTED_AT = new UtcInstant(Instant.parse("2026-10-08T09:00:00Z"));

    @Autowired
    MyBatisTrackingRecordRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    private final Random random = new Random();

    @Test
    void 予定を新しい経路版に置き換えて保存すると区間と経路版と当初の到着予定が新しくなり版が進む() {
        String caseNumber = "RC-2085-" + (1000 + random.nextInt(9000));
        TrackingRecord started = started(caseNumber);
        repository.save(started);
        Schedule redesigned = new Schedule(
                caseNumber,
                2,
                List.of(
                        leg("V100", "JPTYO", "KRPUS", "2026-11-01T00:00:00Z", "2026-11-03T00:00:00Z"),
                        leg("V300", "KRPUS", "CNSHA", "2026-11-05T00:00:00Z", "2026-11-08T00:00:00Z"),
                        leg("V400", "CNSHA", "USLAX", "2026-11-09T00:00:00Z", "2026-11-20T00:00:00Z")));
        TrackingRecord loaded =
                repository.findByRoutingCaseNumberForUpdate(caseNumber).orElseThrow();
        TrackingRecord changed = ((ScheduleReassignmentChange.Changed)
                        loaded.reassignSchedule(caseNumber, 1, redesigned))
                .trackingRecord();

        repository.saveScheduleReassignment(changed);

        TrackingRecord read = repository.findByBookingId(started.bookingId()).orElseThrow();
        assertThat(read.schedule()).isEqualTo(redesigned);
        assertThat(read.originalEta()).isEqualTo(at("2026-11-20T00:00:00Z"));
        assertThat(read.latestEta()).isEqualTo(at("2026-11-20T00:00:00Z"));
        assertThat(read.aggregateVersion()).isEqualTo(started.aggregateVersion() + 1);
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM tracking.scheduled_leg WHERE tracking_number = ?",
                        Integer.class,
                        started.trackingNumber().value()))
                .isEqualTo(3);
    }

    @Test
    void 古い版の追跡記録の置き換えは競合になり予定は変わらない() {
        String caseNumber = "RC-2085-" + (1000 + random.nextInt(9000));
        TrackingRecord started = started(caseNumber);
        repository.save(started);
        Schedule redesigned = new Schedule(caseNumber, 2, TrackingFixture.twoLegs());
        TrackingRecord changed = ((ScheduleReassignmentChange.Changed)
                        started.reassignSchedule(caseNumber, 1, redesigned))
                .trackingRecord();
        repository.saveScheduleReassignment(changed);

        assertThatThrownBy(() -> repository.saveScheduleReassignment(changed))
                .isInstanceOf(ConcurrentTrackingRecordUpdateException.class);
    }

    @Test
    void 案件番号のない追跡記録は空() {
        assertThat(repository.findByRoutingCaseNumberForUpdate("RC-0000-0000")).isEmpty();
    }

    private TrackingRecord started(String caseNumber) {
        return TrackingRecord.start(
                        trackingNumber(),
                        UUID.randomUUID(),
                        new CompanyId(UUID.randomUUID()),
                        new CompanyId(UUID.randomUUID()),
                        new Schedule(caseNumber, 1, TrackingFixture.twoLegs()),
                        STARTED_AT)
                .trackingRecord();
    }

    private TrackingNumber trackingNumber() {
        StringBuilder value = new StringBuilder("CT");
        for (int i = 0; i < 12; i++) {
            value.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return new TrackingNumber(value.toString());
    }
}
