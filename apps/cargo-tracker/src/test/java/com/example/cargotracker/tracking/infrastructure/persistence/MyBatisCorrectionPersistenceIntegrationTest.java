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
import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionApproval;
import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionDismissalResult;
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

        jdbc.update(
                "INSERT INTO tracking.correction (id, tracking_number, correction_no, target_milestone_no, new_kind,"
                        + " new_location_unlocode, new_occurred_at, reason, status, registered_by, registered_at,"
                        + " rejected_by, rejected_at, rejection_reason) VALUES (?, ?, 2, 1, 'PICKUP', 'KRPUS', now(),"
                        + " '誤り', 'REJECTED', ?, now(), ?, now(), '却下の理由')",
                UUID.randomUUID(),
                saved.trackingNumber().value(),
                MANAGER.value(),
                UUID.randomUUID());

        assertThat(reload(saved).corrections()).hasSize(2);
    }

    @Test
    void 登録者本人を承認者にする行はDBが拒む() {
        TrackingRecord saved = savedWithPickup();
        UUID self = MANAGER.value();

        assertThatThrownBy(() -> insertCorrection(saved, 1, "APPLIED", self))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_correction_approver");
    }

    @Test
    void 承認待ちの行は承認者を持てない() {
        TrackingRecord saved = savedWithPickup();
        UUID approver = UUID.randomUUID();

        assertThatThrownBy(() -> insertCorrection(saved, 1, "PENDING_APPROVAL", approver))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_correction_decision");
    }

    @Test
    void ない実績を指す訂正はDBが拒む() {
        TrackingRecord saved = savedWithPickup();
        Object[] values = {UUID.randomUUID(), saved.trackingNumber().value(), MANAGER.value()};

        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO tracking.correction (id, tracking_number, correction_no, target_milestone_no,"
                                + " new_kind, new_location_unlocode, new_occurred_at, reason, status, registered_by,"
                                + " registered_at) VALUES (?, ?, 1, 9, 'PICKUP', 'JPTYO', now(), '誤り',"
                                + " 'PENDING_APPROVAL', ?, now())",
                        values))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_correction_milestone");
    }

    @Test
    void 承認を保存すると訂正は反映済みになり原実績の行の値は変わらず効く値を読み出す() {
        TrackingRecord saved = savedWithPickup();
        repository.update(corrected(saved, "2026-11-01T01:00:00.000001Z", "誤り"));
        TrackingRecord approved = approved(reload(saved));

        repository.update(approved);

        TrackingRecord found = reload(saved);
        assertThat(found.corrections()).isEqualTo(approved.corrections());
        assertThat(found.milestones()).isEqualTo(approved.milestones());
        assertThat(found.recordedMilestones()).isEqualTo(saved.recordedMilestones());
        assertThat(found.latestEta()).isEqualTo(approved.latestEta());
        assertThat(jdbc.queryForObject(
                        "SELECT occurred_at = ? FROM tracking.milestone WHERE tracking_number = ? AND milestone_no = 1",
                        Boolean.class,
                        java.sql.Timestamp.from(Instant.parse("2026-11-01T02:00:00Z")),
                        saved.trackingNumber().value()))
                .isTrue();
    }

    @Test
    void 承認で確認中から出た実績の状態を保存し反映した訂正を持つ追跡記録を続けて更新できる() {
        TrackingRecord saved = savedWithPickup();
        // 集荷より前の時刻の到着は時系列に反するので確認中になる
        repository.update(withMilestone(saved, MilestoneKind.ARRIVAL, "2026-11-01T01:00:00Z"));
        TrackingRecord underReview = reload(saved);
        assertThat(underReview.underReviewReason()).isPresent();
        CorrectionRegistration.Registered registered =
                (CorrectionRegistration.Registered) underReview.registerCorrection(
                        2,
                        new CorrectedMilestoneValue(
                                MilestoneKind.ARRIVAL,
                                new Location("JPTYO"),
                                new UtcInstant(Instant.parse("2026-11-01T03:00:00Z"))),
                        "到着の時刻の誤り",
                        MANAGER,
                        REGISTERED_AT);
        repository.update(registered.trackingRecord());

        repository.update(approved(reload(saved)));

        TrackingRecord found = reload(saved);
        assertThat(found.underReviewReason()).isEmpty();
        assertThat(jdbc.queryForObject(
                        "SELECT state FROM tracking.milestone WHERE tracking_number = ? AND milestone_no = 2",
                        String.class,
                        saved.trackingNumber().value()))
                .isEqualTo("ADOPTED");
        repository.update(withMilestone(found, MilestoneKind.DELIVERY, "2026-11-01T05:00:00Z"));
        assertThat(reload(saved).corrections()).isEqualTo(found.corrections());
    }

    @Test
    void 重なる2つ目の承認は先の確定の後に競合になる() throws Exception {
        TrackingRecord saved = savedWithPickup();
        repository.update(corrected(saved, "2026-11-01T01:00:00Z", "誤り"));
        TrackingRecord pending = reload(saved);
        TrackingRecord first = approved(pending);
        TrackingRecord second = approved(pending);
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
    void 却下を保存して読み出し値は変わらず同じ実績の次の訂正を保存できる() {
        TrackingRecord saved = savedWithPickup();
        repository.update(corrected(saved, "2026-11-01T01:00:00Z", "誤り"));
        TrackingRecord dismissed = dismissed(reload(saved));

        repository.update(dismissed);

        TrackingRecord found = reload(saved);
        assertThat(found.corrections()).isEqualTo(dismissed.corrections());
        assertThat(found.milestones()).isEqualTo(saved.milestones());
        repository.update(corrected(found, "2026-11-01T01:30:00Z", "次の訂正"));
        assertThat(reload(saved).corrections()).hasSize(2);
    }

    @Test
    void 却下の行は却下の3列がそろわなければDBが拒む() {
        TrackingRecord saved = savedWithPickup();

        assertThatThrownBy(() -> insertCorrection(saved, 1, "REJECTED", null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_correction_decision");
    }

    @Test
    void 反映済みの行は承認の列がなければDBが拒む() {
        TrackingRecord saved = savedWithPickup();

        assertThatThrownBy(() -> insertCorrection(saved, 1, "APPLIED", null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_correction_decision");
    }

    @Test
    void 承認と重なる却下は承認の確定の後に競合になり反映は残る() throws Exception {
        TrackingRecord saved = savedWithPickup();
        repository.update(corrected(saved, "2026-11-01T01:00:00Z", "誤り"));
        TrackingRecord pending = reload(saved);
        TrackingRecord approval = approved(pending);
        TrackingRecord dismissal = dismissed(pending);
        CountDownLatch firstWritten = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        CompletableFuture<Void> holding = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(status -> {
            repository.update(approval);
            firstWritten.countDown();
            awaitQuietly(release);
        }));
        assertThat(firstWritten.await(10, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<Void> waiting = CompletableFuture.runAsync(
                () -> transaction.executeWithoutResult(status -> repository.update(dismissal)));
        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
                .until(() -> jdbc.queryForObject(
                                "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'", Integer.class)
                        > 0);
        release.countDown();
        holding.get(10, TimeUnit.SECONDS);

        assertThatThrownBy(() -> waiting.get(10, TimeUnit.SECONDS))
                .hasCauseInstanceOf(ConcurrentTrackingRecordUpdateException.class);
        assertThat(reload(saved).corrections()).isEqualTo(approval.corrections());
    }

    @Test
    void 完了した追跡の訂正の承認を保存すると原実績の行は変わらず完了のまま読み出す() {
        TrackingRecord pickedUp = savedWithPickup();
        repository.update(withMilestone(pickedUp, MilestoneKind.DELIVERY, "2026-11-01T05:00:00Z"));
        TrackingRecord delivered = reload(pickedUp);
        repository.update(corrected(delivered, "2026-11-01T01:00:00Z", "完了の後に見つけた誤り"));
        TrackingRecord pending = reload(pickedUp);

        repository.update(approved(pending));

        TrackingRecord found = reload(pickedUp);
        assertThat(found.corrections().getFirst().status().name()).isEqualTo("APPLIED");
        assertThat(found.recordedMilestones()).isEqualTo(delivered.recordedMilestones());
        assertThat(found.milestones().getFirst().occurredAt())
                .isEqualTo(new UtcInstant(Instant.parse("2026-11-01T01:00:00Z")));
        assertThat(found.completed()).isTrue();
        assertThat(found.currentStatus().name()).isEqualTo("DELIVERED");
    }

    private static TrackingRecord dismissed(TrackingRecord pending) {
        int correctionNo = pending.corrections().getLast().correctionNo();
        return ((CorrectionDismissalResult.Dismissed) pending.dismissCorrection(
                        correctionNo, new UserId(UUID.randomUUID()), "元の記録が正しい", REGISTERED_AT))
                .trackingRecord();
    }

    private static TrackingRecord approved(TrackingRecord pending) {
        int correctionNo = pending.corrections().getLast().correctionNo();
        return ((CorrectionApproval.Approved)
                        pending.approveCorrection(correctionNo, new UserId(UUID.randomUUID()), REGISTERED_AT))
                .trackingRecord();
    }

    private void insertCorrection(TrackingRecord target, int correctionNo, String status, UUID approvedBy) {
        jdbc.update(
                "INSERT INTO tracking.correction (id, tracking_number, correction_no, target_milestone_no, new_kind,"
                        + " new_location_unlocode, new_occurred_at, reason, status, registered_by, registered_at,"
                        + " approved_by, approved_at) VALUES (?, ?, ?, 1, 'PICKUP', 'KRPUS', now(), '誤り', ?, ?, now(),"
                        + " ?::uuid, CASE WHEN ?::uuid IS NULL THEN NULL ELSE now() END)",
                UUID.randomUUID(),
                target.trackingNumber().value(),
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

    private TrackingRecord reload(TrackingRecord target) {
        return repository.findByTrackingNumber(target.trackingNumber()).orElseThrow();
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
