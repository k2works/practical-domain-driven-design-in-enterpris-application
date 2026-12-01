package com.example.cargotracker.tracking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.domain.model.TrackingFixture;
import com.example.cargotracker.tracking.domain.model.aggregates.ConcurrentTrackingRecordUpdateException;
import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionRegistration;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.time.Duration;
import java.time.Instant;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** 訂正の永続化と tracking.correction の制約（PostgreSQL。US-13、T-INV-06。Bolt 73）。 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MyBatisCorrectionPersistenceIntegrationTest {

    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final UtcInstant STARTED_AT = new UtcInstant(Instant.parse("2026-10-08T09:00:00.123456Z"));
    private static final UtcInstant REGISTERED_AT = new UtcInstant(Instant.parse("2026-11-02T00:00:00.456789Z"));
    private static final UserId MANAGER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000073004"));

    @Autowired
    MyBatisTrackingRecordRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transaction;

    private final Random random = new Random();

    @Test
    void 訂正を保存して読み出し原実績の行は変えない() {
        TrackingRecord saved = savedWithPickup();
        TrackingRecord corrected = corrected(saved, "2026-11-01T01:00:00.000001Z", "現場記録の読み違い");

        repository.update(corrected);

        TrackingRecord found = reload(saved);
        assertThat(found.corrections()).isEqualTo(corrected.corrections());
        assertThat(found.milestones()).isEqualTo(saved.milestones());
        assertThat(found.aggregateVersion()).isEqualTo(saved.aggregateVersion() + 1);
    }

    @Test
    void 訂正を持つ追跡記録に実績を足しても訂正は残る() {
        TrackingRecord saved = savedWithPickup();
        repository.update(corrected(saved, "2026-11-01T01:00:00Z", "誤り"));
        TrackingRecord found = reload(saved);
        assertThat(found.corrections()).hasSize(1);

        repository.update(withMilestone(found, MilestoneKind.DEPARTURE, "2026-11-01T04:00:00Z"));

        assertThat(reload(saved).corrections()).isEqualTo(found.corrections());
    }

    @Test
    void 重なる2つ目の登録は先の確定の後に競合になり訂正は1件だけ() throws Exception {
        TrackingRecord saved = savedWithPickup();
        TrackingRecord first = corrected(saved, "2026-11-01T01:00:00Z", "先の登録");
        TrackingRecord second = corrected(saved, "2026-11-01T01:30:00Z", "後の登録");
        CountDownLatch firstWritten = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        CompletableFuture<Void> holding = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(status -> {
            repository.update(first);
            firstWritten.countDown();
            awaitQuietly(release);
        }));
        assertThat(firstWritten.await(10, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<Void> waiting =
                CompletableFuture.runAsync(() -> transaction.executeWithoutResult(status -> repository.update(second)));
        // 後の登録が行のロックを待っていることを確かめてから、先の登録を確定する
        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
                .until(() -> jdbc.queryForObject(
                                "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'", Integer.class)
                        > 0);
        release.countDown();
        holding.get(10, TimeUnit.SECONDS);

        assertThatThrownBy(() -> waiting.get(10, TimeUnit.SECONDS))
                .hasCauseInstanceOf(ConcurrentTrackingRecordUpdateException.class);
        assertThat(reload(saved).corrections()).isEqualTo(first.corrections());
    }

    @Test
    void 同じ実績の承認待ちの2件目はDBが拒む() {
        TrackingRecord saved = savedWithPickup();
        repository.update(corrected(saved, "2026-11-01T01:00:00Z", "誤り"));

        assertThatThrownBy(() -> insertCorrection(saved, 2, "PENDING_APPROVAL", null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ux_correction_pending_milestone");
    }

    @Test
    void 承認待ちでない訂正は同じ実績に重ねて持てる() {
        TrackingRecord saved = savedWithPickup();
        repository.update(corrected(saved, "2026-11-01T01:00:00Z", "誤り"));

        insertCorrection(saved, 2, "REJECTED", null);

        assertThat(reload(saved).corrections()).hasSize(2);
    }

    @Test
    void 登録者本人を承認者にする行はDBが拒む() {
        TrackingRecord saved = savedWithPickup();

        assertThatThrownBy(() -> insertCorrection(saved, 1, "APPLIED", MANAGER.value()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_correction_approver");
    }

    @Test
    void 承認待ちの行は承認者を持てない() {
        TrackingRecord saved = savedWithPickup();

        assertThatThrownBy(() -> insertCorrection(saved, 1, "PENDING_APPROVAL", UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_correction_approval");
    }

    @Test
    void ない実績を指す訂正はDBが拒む() {
        TrackingRecord saved = savedWithPickup();

        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO tracking.correction (id, tracking_number, correction_no, target_milestone_no,"
                                + " new_kind, new_location_unlocode, new_occurred_at, reason, status, registered_by,"
                                + " registered_at) VALUES (?, ?, 1, 9, 'PICKUP', 'JPTYO', now(), '誤り',"
                                + " 'PENDING_APPROVAL', ?, now())",
                        UUID.randomUUID(),
                        saved.trackingNumber().value(),
                        MANAGER.value()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_correction_milestone");
    }

    private void insertCorrection(TrackingRecord record, int correctionNo, String status, UUID approvedBy) {
        jdbc.update(
                "INSERT INTO tracking.correction (id, tracking_number, correction_no, target_milestone_no, new_kind,"
                        + " new_location_unlocode, new_occurred_at, reason, status, registered_by, registered_at,"
                        + " approved_by, approved_at) VALUES (?, ?, ?, 1, 'PICKUP', 'KRPUS', now(), '誤り', ?, ?, now(),"
                        + " ?::uuid, CASE WHEN ?::uuid IS NULL THEN NULL ELSE now() END)",
                UUID.randomUUID(),
                record.trackingNumber().value(),
                correctionNo,
                status,
                MANAGER.value(),
                approvedBy,
                approvedBy);
    }

    private TrackingRecord savedWithPickup() {
        TrackingRecord started = TrackingRecord.start(
                        trackingNumber(),
                        UUID.randomUUID(),
                        new CompanyId(UUID.randomUUID()),
                        new CompanyId(UUID.randomUUID()),
                        TrackingFixture.schedule(),
                        STARTED_AT)
                .trackingRecord();
        repository.save(started);
        repository.update(withMilestone(started, MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"));
        return reload(started);
    }

    private TrackingRecord reload(TrackingRecord record) {
        return repository.findByTrackingNumber(record.trackingNumber()).orElseThrow();
    }

    private static TrackingRecord withMilestone(TrackingRecord current, MilestoneKind kind, String occurredAt) {
        UtcInstant at = new UtcInstant(Instant.parse(occurredAt));
        return current.registerMilestone(
                        kind,
                        new Location("JPTYO"),
                        at,
                        new Source(SourceKind.FIELD_RECORD, "F-" + kind, at),
                        MANAGER,
                        REGISTERED_AT)
                .trackingRecord();
    }

    private static TrackingRecord corrected(TrackingRecord current, String occurredAt, String reason) {
        return ((CorrectionRegistration.Registered) current.registerCorrection(
                        1,
                        new CorrectedMilestoneValue(
                                MilestoneKind.PICKUP, new Location("JPTYO"), new UtcInstant(Instant.parse(occurredAt))),
                        reason,
                        MANAGER,
                        REGISTERED_AT))
                .trackingRecord();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            assertThat(latch.await(20, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private TrackingNumber trackingNumber() {
        StringBuilder value = new StringBuilder("CT");
        for (int i = 0; i < 12; i++) {
            value.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return new TrackingNumber(value.toString());
    }
}
