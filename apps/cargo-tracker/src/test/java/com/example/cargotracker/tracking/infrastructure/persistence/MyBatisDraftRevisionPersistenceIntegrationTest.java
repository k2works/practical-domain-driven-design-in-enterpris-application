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
import com.example.cargotracker.tracking.domain.model.aggregates.DraftRevisionResult;
import com.example.cargotracker.tracking.domain.model.aggregates.ExternalMilestoneReceipt;
import com.example.cargotracker.tracking.domain.model.aggregates.MilestoneAdoption;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalMilestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalOrigin;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.time.Instant;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** 下書きの修正の永続化と tracking.draft_revision の制約（PostgreSQL。US-13 AC4、T-INV-07。Bolt 75）。 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MyBatisDraftRevisionPersistenceIntegrationTest {

    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final UtcInstant STARTED_AT = new UtcInstant(Instant.parse("2026-10-08T09:00:00.123456Z"));
    private static final UtcInstant OCCURRED = new UtcInstant(Instant.parse("2026-11-01T02:00:00Z"));
    private static final UtcInstant REVISED_AT = new UtcInstant(Instant.parse("2026-11-02T00:00:00.456789Z"));
    private static final UserId MANAGER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000075004"));
    private static final UserId STEWARD = new UserId(UUID.fromString("00000000-0000-0000-0000-000000075005"));

    @Autowired
    MyBatisTrackingRecordRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    private final Random random = new Random();

    @Test
    void 修正を保存して読み出し原実績の行は変えない() {
        TrackingRecord saved = savedWithDraft();
        TrackingRecord revised = revised(saved, "JPTYO");

        repository.update(revised);

        TrackingRecord found = reload(saved);
        assertThat(found.draftRevisions()).isEqualTo(revised.draftRevisions());
        assertThat(found.milestones()).isEqualTo(revised.milestones());
        assertThat(found.recordedMilestones()).isEqualTo(saved.recordedMilestones());
        assertThat(found.aggregateVersion()).isEqualTo(saved.aggregateVersion() + 1);
        assertThat(row(saved)).containsEntry("location_unlocode", "KRPUS").containsEntry("state", "DRAFT");
    }

    @Test
    void 直した下書きを2回直して採用を保存すると原実績の行の値は取り込んだままで修正は2件残る() {
        TrackingRecord saved = savedWithDraft();
        repository.update(revised(saved, "JPTYO"));
        repository.update(revised(reload(saved), "JPOSA"));
        TrackingRecord twice = reload(saved);
        TrackingRecord adopted =
                ((MilestoneAdoption.Adopted) twice.adoptCandidate(1, MANAGER, REVISED_AT)).trackingRecord();

        repository.update(adopted);

        TrackingRecord found = reload(saved);
        assertThat(found.draftRevisions()).isEqualTo(twice.draftRevisions()).hasSize(2);
        assertThat(found.milestones()).isEqualTo(adopted.milestones());
        assertThat(found.milestones().getFirst().location()).isEqualTo(new Location("JPOSA"));
        assertThat(found.recordedMilestones().getFirst().location()).isEqualTo(new Location("KRPUS"));
        assertThat(row(saved)).containsEntry("location_unlocode", "KRPUS").containsEntry("state", "ADOPTED");
    }

    @Test
    void 同じ版からの2つ目の修正は競合になり修正は1件だけ() {
        TrackingRecord saved = savedWithDraft();
        TrackingRecord first = revised(saved, "JPTYO");
        repository.update(first);
        TrackingRecord second = revised(saved, "JPOSA");

        assertThatThrownBy(() -> repository.update(second)).isInstanceOf(ConcurrentTrackingRecordUpdateException.class);

        assertThat(reload(saved).draftRevisions()).isEqualTo(first.draftRevisions());
    }

    @Test
    void 修正を持つ追跡記録に下書きを受けても修正は残る() {
        TrackingRecord saved = savedWithDraft();
        repository.update(revised(saved, "JPTYO"));
        TrackingRecord found = reload(saved);

        repository.update(received(found, "JPOSA", "2026-11-01T02:20:00Z"));

        TrackingRecord after = reload(saved);
        assertThat(after.draftRevisions()).isEqualTo(found.draftRevisions()).hasSize(1);
        assertThat(after.milestones()).hasSize(2);
        assertThat(after.milestones().getFirst().state()).isEqualTo(MilestoneState.DRAFT);
    }

    @Test
    void ない実績を指す修正はDBが拒む() {
        TrackingRecord saved = savedWithDraft();

        assertThatThrownBy(() -> insertRevision(saved, 1, 9))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_draft_revision_milestone");
    }

    @Test
    void 同じ修正番号の2件目はDBが拒む() {
        TrackingRecord saved = savedWithDraft();
        insertRevision(saved, 1, 1);

        assertThatThrownBy(() -> insertRevision(saved, 1, 1))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_draft_revision_no");
    }

    private void insertRevision(TrackingRecord target, int revisionNo, int milestoneNo) {
        jdbc.update(
                "INSERT INTO tracking.draft_revision (id, tracking_number, revision_no, target_milestone_no, new_kind,"
                        + " new_location_unlocode, new_occurred_at, revised_by, revised_at)"
                        + " VALUES (?, ?, ?, ?, 'DEPARTURE', 'JPTYO', now(), ?, now())",
                UUID.randomUUID(),
                target.trackingNumber().value(),
                revisionNo,
                milestoneNo,
                MANAGER.value());
    }

    private Map<String, Object> row(TrackingRecord target) {
        return jdbc.queryForMap(
                "SELECT location_unlocode, state FROM tracking.milestone WHERE tracking_number = ? AND milestone_no = 1",
                target.trackingNumber().value());
    }

    private TrackingRecord savedWithDraft() {
        TrackingRecord started = TrackingRecord.start(
                        trackingNumber(),
                        UUID.randomUUID(),
                        new CompanyId(UUID.randomUUID()),
                        new CompanyId(UUID.randomUUID()),
                        TrackingFixture.schedule(),
                        STARTED_AT)
                .trackingRecord();
        repository.save(started);
        repository.update(received(started, "KRPUS", "2026-11-01T02:10:00Z"));
        return reload(started);
    }

    private static TrackingRecord received(TrackingRecord current, String location, String publishedAt) {
        UtcInstant published = new UtcInstant(Instant.parse(publishedAt));
        ExternalMilestone external = new ExternalMilestone(
                current.trackingNumber(),
                MilestoneKind.DEPARTURE,
                new Location(location),
                OCCURRED,
                new Source(SourceKind.EXTERNAL_RECORD, current.trackingNumber().value() + publishedAt, published),
                new ExternalOrigin(UUID.fromString("00000000-0000-0000-0000-000000075001"), "MS-0001", published),
                STEWARD);
        return ((ExternalMilestoneReceipt.Received) current.receiveExternalMilestone(external, published))
                .trackingRecord();
    }

    private static TrackingRecord revised(TrackingRecord current, String location) {
        return ((DraftRevisionResult.Revised) current.reviseDraft(
                        1,
                        new CorrectedMilestoneValue(MilestoneKind.DEPARTURE, new Location(location), OCCURRED),
                        MANAGER,
                        REVISED_AT))
                .trackingRecord();
    }

    private TrackingRecord reload(TrackingRecord target) {
        return repository.findByTrackingNumber(target.trackingNumber()).orElseThrow();
    }

    private TrackingNumber trackingNumber() {
        StringBuilder value = new StringBuilder("CT");
        for (int i = 0; i < 12; i++) {
            value.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return new TrackingNumber(value.toString());
    }
}
