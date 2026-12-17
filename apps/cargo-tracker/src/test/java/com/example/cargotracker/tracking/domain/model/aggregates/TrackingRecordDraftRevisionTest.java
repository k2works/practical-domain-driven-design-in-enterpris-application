package com.example.cargotracker.tracking.domain.model.aggregates;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.BOOKING_ID;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.CONSIGNEE;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.SHIPPER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.STARTED_AT;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.at;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.schedule;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevision;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevisionRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalMilestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalOrigin;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 下書き実績の修正（US-13 AC4、T-INV-07。Bolt 75、台帳 D-182）。 */
class TrackingRecordDraftRevisionTest {

    private static final UUID DATA_SOURCE = UUID.fromString("00000000-0000-0000-0000-000000750001");
    private static final UserId STEWARD = new UserId(UUID.fromString("00000000-0000-0000-0000-000000750002"));
    private static final UserId MANAGER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000750003"));
    private static final UserId ANOTHER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000750004"));
    private static final Location TOKYO = new Location("JPTYO");
    private static final Location BUSAN = new Location("KRPUS");
    private static final UtcInstant OCCURRED = at("2026-11-19T00:00:00Z");
    private static final UtcInstant NOW = at("2026-11-20T00:00:00Z");

    @Test
    void 下書きを直すと効く値が変わり直した人と時刻が残って取り込んだ値と状態は変わらない() {
        TrackingRecord drafted = drafted();

        TrackingRecord after = revised(drafted, 1, value(TOKYO));

        assertThat(after.draftRevisions()).containsExactly(new DraftRevision(1, 1, value(TOKYO), MANAGER, NOW));
        assertThat(after.milestones().getFirst().location()).isEqualTo(TOKYO);
        assertThat(after.milestones().getFirst().state()).isEqualTo(MilestoneState.DRAFT);
        assertThat(after.milestones().getFirst().source())
                .isEqualTo(drafted.milestones().getFirst().source());
        assertThat(after.recordedMilestones()).isEqualTo(drafted.recordedMilestones());
        assertThat(after.corrections()).isEmpty();
        assertThat(after.currentStatus()).isEqualTo(drafted.currentStatus());
        assertThat(after.latestEta()).isEqualTo(drafted.latestEta());
        assertThat(after.customerView()).isEqualTo(drafted.customerView());
        assertThat(after.aggregateVersion()).isEqualTo(drafted.aggregateVersion());
    }

    @Test
    void もう一度直すと修正番号が増えて前の修正も残り比べるのは効く値() {
        TrackingRecord once = revised(drafted(), 1, value(TOKYO));

        TrackingRecord twice = revised(once, 1, value(BUSAN));

        assertThat(twice.draftRevisions()).extracting(DraftRevision::revisionNo).containsExactly(1, 2);
        assertThat(twice.milestones().getFirst().location()).isEqualTo(BUSAN);
        assertRefused(once, 1, value(TOKYO), DraftRevisionRefusal.UNCHANGED);
    }

    @Test
    void 直した下書きを採用すると直した値が採用され原実績は取り込んだ値のまま() {
        TrackingRecord revised = revised(drafted(), 1, value(TOKYO));

        assertThat(revised.adoptCandidate(1, MANAGER, NOW))
                .isInstanceOfSatisfying(MilestoneAdoption.Adopted.class, adopted -> {
                    TrackingRecord after = adopted.trackingRecord();
                    assertThat(adopted.milestone().location()).isEqualTo(TOKYO);
                    assertThat(after.milestones().getFirst().location()).isEqualTo(TOKYO);
                    assertThat(after.milestones().getFirst().state()).isEqualTo(MilestoneState.ADOPTED);
                    assertThat(after.recordedMilestones().getFirst().location()).isEqualTo(BUSAN);
                    assertThat(after.recordedMilestones().getFirst().state()).isEqualTo(MilestoneState.ADOPTED);
                    assertThat(after.draftRevisions()).isEqualTo(revised.draftRevisions());
                });
    }

    @Test
    void 直して採用した実績の訂正は直した値と比べ反映した訂正は修正の上に重なる() {
        TrackingRecord adopted = ((MilestoneAdoption.Adopted)
                        revised(drafted(), 1, value(TOKYO)).adoptCandidate(1, MANAGER, NOW))
                .trackingRecord();

        TrackingRecord pending = ((CorrectionRegistration.Registered)
                        adopted.registerCorrection(1, value(new Location("JPYOK")), "港の読み違い", MANAGER, NOW))
                .trackingRecord();
        TrackingRecord applied =
                ((CorrectionApproval.Approved) pending.approveCorrection(1, ANOTHER, NOW)).trackingRecord();

        assertThat(applied.milestones().getFirst().location()).isEqualTo(new Location("JPYOK"));
        assertThat(applied.recordedMilestones().getFirst().location()).isEqualTo(BUSAN);
        assertThat(applied.draftRevisions()).hasSize(1);
        assertThat(adopted.registerCorrection(1, value(TOKYO), "理由", MANAGER, NOW))
                .isInstanceOf(CorrectionRegistration.Rejected.class);
    }

    @Test
    void 直した後に提供元の新しい版が届くと新しい版が候補になり直した下書きは直せない() {
        TrackingRecord revised = revised(drafted(), 1, value(TOKYO));

        TrackingRecord newer = received(revised, new Location("JPOSA"), "2026-11-19T11:00:00Z", "r-2");

        assertThat(newer.groupsOf().getFirst().candidate().orElseThrow().milestoneNo())
                .isEqualTo(2);
        assertThat(newer.milestones().get(0).location()).isEqualTo(TOKYO);
        assertThat(newer.milestones().get(1).location()).isEqualTo(new Location("JPOSA"));
        assertThat(newer.draftRevisions()).isEqualTo(revised.draftRevisions());
        assertThat(newer.draftRevisionBlocker(1)).contains(DraftRevisionRefusal.NOT_CANDIDATE);
        assertThat(newer.draftRevisionBlocker(2)).isEmpty();
        assertRefused(newer, 1, value(BUSAN), DraftRevisionRefusal.NOT_CANDIDATE);
    }

    @Test
    void 直した下書きの同じ出典の再配信は受け取り済みのまま() {
        TrackingRecord revised = revised(drafted(), 1, value(TOKYO));

        assertThat(revised.receiveExternalMilestone(external(BUSAN, "2026-11-19T10:00:00Z", "r-1"), NOW))
                .isInstanceOf(ExternalMilestoneReceipt.AlreadyReceived.class);
    }

    @Test
    void ない実績と採用した実績は直せない() {
        TrackingRecord adopted =
                ((MilestoneAdoption.Adopted) drafted().adoptCandidate(1, MANAGER, NOW)).trackingRecord();

        assertRefused(drafted(), 2, value(TOKYO), DraftRevisionRefusal.MILESTONE_NOT_FOUND);
        assertRefused(adopted, 1, value(TOKYO), DraftRevisionRefusal.NOT_CANDIDATE);
        assertThat(adopted.draftRevisionBlocker(1)).contains(DraftRevisionRefusal.NOT_CANDIDATE);
    }

    @Test
    void 取消済みの追跡の下書きは直せない() {
        TrackingRecord cancelled = CancelledTrackingRecords.cancelled(drafted());

        assertRefused(cancelled, 1, value(TOKYO), DraftRevisionRefusal.BOOKING_CANCELLED);
        assertThat(cancelled.draftRevisionBlocker(1)).contains(DraftRevisionRefusal.BOOKING_CANCELLED);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "値が同じ, KRPUS, 2026-11-19T00:00:00Z, UNCHANGED",
        "発生時刻が修正の時刻より後, JPTYO, 2026-11-20T00:00:01Z, OCCURRED_IN_FUTURE"
    })
    void 受け付けない値(String name, String location, String occurredAt, DraftRevisionRefusal refusal) {
        assertRefused(
                drafted(),
                1,
                new CorrectedMilestoneValue(MilestoneKind.DEPARTURE, new Location(location), at(occurredAt)),
                refusal);
    }

    @Test
    void 発生時刻が修正の時刻と同じ修正と種類だけの修正は受け付ける() {
        assertThat(revised(drafted(), 1, new CorrectedMilestoneValue(MilestoneKind.ARRIVAL, BUSAN, NOW))
                        .milestones()
                        .getFirst()
                        .kind())
                .isEqualTo(MilestoneKind.ARRIVAL);
    }

    private static CorrectedMilestoneValue value(Location location) {
        return new CorrectedMilestoneValue(MilestoneKind.DEPARTURE, location, OCCURRED);
    }

    private static void assertRefused(
            TrackingRecord trackingRecord,
            int milestoneNo,
            CorrectedMilestoneValue value,
            DraftRevisionRefusal refusal) {
        assertThat(trackingRecord.reviseDraft(milestoneNo, value, MANAGER, NOW))
                .isEqualTo(new DraftRevisionResult.Refused(refusal));
    }

    private static TrackingRecord revised(
            TrackingRecord trackingRecord, int milestoneNo, CorrectedMilestoneValue value) {
        return ((DraftRevisionResult.Revised) trackingRecord.reviseDraft(milestoneNo, value, MANAGER, NOW))
                .trackingRecord();
    }

    /** 場所が KRPUS の下書きを 1 件持つ追跡記録。 */
    private static TrackingRecord drafted() {
        TrackingRecord started = TrackingRecord.start(
                        TRACKING_NUMBER, BOOKING_ID, SHIPPER, CONSIGNEE, schedule(), STARTED_AT)
                .trackingRecord();
        return received(started, BUSAN, "2026-11-19T10:00:00Z", "r-1");
    }

    private static TrackingRecord received(
            TrackingRecord trackingRecord, Location location, String publishedAt, String reference) {
        return ((ExternalMilestoneReceipt.Received) trackingRecord.receiveExternalMilestone(
                        external(location, publishedAt, reference), at(publishedAt)))
                .trackingRecord();
    }

    private static ExternalMilestone external(Location location, String publishedAt, String reference) {
        return new ExternalMilestone(
                TRACKING_NUMBER,
                MilestoneKind.DEPARTURE,
                location,
                OCCURRED,
                new Source(SourceKind.EXTERNAL_RECORD, reference, at("2026-11-19T01:00:00Z")),
                new ExternalOrigin(DATA_SOURCE, "MS-0001", at(publishedAt)),
                STEWARD);
    }
}
