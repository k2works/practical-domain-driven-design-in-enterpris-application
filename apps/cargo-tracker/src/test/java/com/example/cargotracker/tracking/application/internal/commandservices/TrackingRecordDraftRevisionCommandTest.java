package com.example.cargotracker.tracking.application.internal.commandservices;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.BOOKING_ID;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.CONSIGNEE;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.SHIPPER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.STARTED_AT;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.at;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.schedule;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.acceptance.InMemoryTrackingRecordRepository;
import com.example.cargotracker.tracking.application.internal.commands.ReviseDraftCommand;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordScope;
import com.example.cargotracker.tracking.domain.model.aggregates.ExternalMilestoneReceipt;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevisionRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalMilestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalOrigin;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 下書き実績の修正の入力ポート（US-13 AC4。Bolt 75）。 */
class TrackingRecordDraftRevisionCommandTest {

    private static final UserId OPERATOR = new UserId(UUID.fromString("00000000-0000-0000-0000-000000075006"));
    private static final Instant NOW = Instant.parse("2026-11-01T03:00:00Z");
    private static final AuthenticatedActor MANAGER =
            AuthenticatedActorFixture.trackingManagerHandling(OPERATOR, SHIPPER);
    private static final AuthenticatedActor OUTSIDER =
            AuthenticatedActorFixture.trackingManagerHandling(OPERATOR, new CompanyId(UUID.randomUUID()));
    private static final AuthenticatedActor SUPPORT =
            AuthenticatedActorFixture.customerSupportHandling(OPERATOR, SHIPPER);

    private final InMemoryTrackingRecordRepository repository = new InMemoryTrackingRecordRepository();
    private final List<Object> published = new ArrayList<>();
    private final TrackingRecordCommandService service = new TrackingRecordCommandService(
            repository,
            Clock.fixed(NOW, ZoneOffset.UTC),
            new TrackingRecordScope(repository),
            published::add,
            entry -> {});

    @BeforeEach
    void 外部原本の下書きを受けた追跡記録がある() {
        TrackingRecord started = TrackingRecord.start(
                        TRACKING_NUMBER, BOOKING_ID, SHIPPER, CONSIGNEE, schedule(), STARTED_AT)
                .trackingRecord();
        repository.save(started);
        UtcInstant published75 = at("2026-11-01T02:10:00Z");
        repository.update(((ExternalMilestoneReceipt.Received) started.receiveExternalMilestone(
                        new ExternalMilestone(
                                TRACKING_NUMBER,
                                MilestoneKind.DEPARTURE,
                                new Location("KRPUS"),
                                at("2026-11-01T02:00:00Z"),
                                new Source(SourceKind.EXTERNAL_RECORD, "r-75", published75),
                                new ExternalOrigin(UUID.randomUUID(), "MS-0001", published75),
                                OPERATOR),
                        published75))
                .trackingRecord());
    }

    @Test
    void 直すと直した人と時刻を持つ修正を保存して版を1増やしイベントは発行しない() {
        assertThat(service.reviseDraft(command(1, "JPTYO"), MANAGER)).isEqualTo(new DraftRevisionOutcome.Revised(1));

        TrackingRecord saved = saved();
        assertThat(saved.draftRevisions()).singleElement().satisfies(revision -> {
            assertThat(revision.revisedBy()).isEqualTo(OPERATOR);
            assertThat(revision.revisedAt()).isEqualTo(new UtcInstant(NOW));
        });
        assertThat(saved.aggregateVersion()).isEqualTo(2);
        assertThat(published).isEmpty();
    }

    @Test
    void 同じ画面からの二重送信は競合になり修正は1件のまま() {
        service.reviseDraft(command(1, "JPTYO"), MANAGER);

        assertThat(service.reviseDraft(command(1, "JPTYO"), MANAGER)).isEqualTo(new DraftRevisionOutcome.Conflict());
        assertThat(saved().draftRevisions()).hasSize(1);
    }

    @Test
    void 理由のある拒否と古い版と担当の外と役割のない修正は何も書かない() {
        assertThat(service.reviseDraft(command(1, "KRPUS"), MANAGER))
                .isEqualTo(new DraftRevisionOutcome.Refused(DraftRevisionRefusal.UNCHANGED));
        assertThat(service.reviseDraft(command(0, "JPTYO"), MANAGER)).isEqualTo(new DraftRevisionOutcome.Conflict());
        assertThat(service.reviseDraft(command(0, "JPTYO"), OUTSIDER)).isEqualTo(new DraftRevisionOutcome.OutOfScope());
        assertThat(service.reviseDraft(command(1, "JPTYO"), SUPPORT))
                .isEqualTo(new DraftRevisionOutcome.NotPermitted());
        assertThat(service.reviseDraft(
                        new ReviseDraftCommand(new TrackingNumber("CTZZZZZZZZ9999"), 1, 1, value("JPTYO")), MANAGER))
                .isEqualTo(new DraftRevisionOutcome.NotFound());
        assertThat(saved().draftRevisions()).isEmpty();
        assertThat(saved().aggregateVersion()).isEqualTo(1);
    }

    private TrackingRecord saved() {
        return repository.findByTrackingNumber(TRACKING_NUMBER).orElseThrow();
    }

    private static CorrectedMilestoneValue value(String location) {
        return new CorrectedMilestoneValue(MilestoneKind.DEPARTURE, new Location(location), at("2026-11-01T02:00:00Z"));
    }

    private static ReviseDraftCommand command(long expectedVersion, String location) {
        return new ReviseDraftCommand(TRACKING_NUMBER, expectedVersion, 1, value(location));
    }
}
