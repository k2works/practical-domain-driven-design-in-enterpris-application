package com.example.cargotracker.tracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.application.internal.commands.RegisterCorrectionCommand;
import com.example.cargotracker.tracking.application.internal.commands.ReviseDraftCommand;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionApprovalOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionDismissalOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionRegistrationOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.DraftRevisionOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingRecordCommandService;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionApprovalRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import java.time.Instant;
import java.util.UUID;

/** 主要実績の訂正の受入シナリオのステップ（US-13。Bolt 73）。 */
public class MilestoneCorrectionSteps {

    private static final UserId TRACKING_MANAGER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000073003"));

    private static final UserId ANOTHER_MANAGER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000074003"));

    private final InMemoryTrackingRecordRepository trackingRecords;
    private final TrackingRecordCommandService commandService;
    private CorrectionRegistrationOutcome outcome;
    private CorrectionApprovalOutcome approval;
    private CorrectionDismissalOutcome dismissal;
    private DraftRevisionOutcome revision;

    public MilestoneCorrectionSteps(
            InMemoryTrackingRecordRepository trackingRecords, TrackingRecordCommandService commandService) {
        this.trackingRecords = trackingRecords;
        this.commandService = commandService;
    }

    @もし("追跡管理者が実績 {int} の発生時刻を {string} に、理由 {string} で訂正する")
    public void 発生時刻を訂正する(int milestoneNo, String occurredAt, String reason) {
        TrackingRecord current = onlyTrackingRecord();
        Milestone target = current.milestones().get(milestoneNo - 1);
        outcome = commandService.registerCorrection(
                new RegisterCorrectionCommand(
                        current.trackingNumber(),
                        current.aggregateVersion(),
                        milestoneNo,
                        new CorrectedMilestoneValue(target.kind(), target.location(), at(occurredAt)),
                        reason),
                AuthenticatedActorFixture.trackingManagerHandling(TRACKING_MANAGER, current.shipperCompanyId()));
    }

    @ならば("実績 {int} の訂正 {int} が登録される")
    public void 訂正が登録される(int milestoneNo, int correctionNo) {
        assertThat(outcome).isEqualTo(new CorrectionRegistrationOutcome.Registered(correctionNo, milestoneNo));
    }

    @ならば("実績 {int} の訂正は発生時刻 {string}・理由 {string} である")
    public void 訂正の内容(int milestoneNo, String occurredAt, String reason) {
        Correction correction = onlyCorrectionOf(milestoneNo);
        assertThat(correction.value().occurredAt()).isEqualTo(at(occurredAt));
        assertThat(correction.reason()).isEqualTo(reason);
    }

    @ならば("実績 {int} の訂正は承認待ちである")
    public void 訂正は承認待ち(int milestoneNo) {
        assertThat(onlyCorrectionOf(milestoneNo).status()).isEqualTo(CorrectionStatus.PENDING_APPROVAL);
    }

    @ならば("訂正は理由 {string} で拒否される")
    public void 訂正は拒否される(String reason) {
        assertThat(outcome).isEqualTo(new CorrectionRegistrationOutcome.Rejected(reason(reason)));
    }

    @ならば("追跡記録の訂正は {int} 件である")
    public void 訂正の件数(int count) {
        assertThat(onlyTrackingRecord().corrections()).hasSize(count);
    }

    @もし("登録した追跡管理者が訂正 {int} を承認する")
    public void 本人が承認する(int correctionNo) {
        approve(correctionNo, TRACKING_MANAGER);
    }

    @もし("別の追跡管理者が訂正 {int} を承認する")
    public void 別の追跡管理者が承認する(int correctionNo) {
        approve(correctionNo, ANOTHER_MANAGER);
    }

    private void approve(int correctionNo, UserId approver) {
        TrackingRecord current = onlyTrackingRecord();
        approval = commandService.approveCorrection(
                current.trackingNumber(),
                correctionNo,
                current.aggregateVersion(),
                AuthenticatedActorFixture.trackingManagerHandling(approver, current.shipperCompanyId()));
    }

    @ならば("訂正の承認は理由 {string} で拒否される")
    public void 承認は拒否される(String reason) {
        assertThat(reason).isEqualTo("本人の訂正");
        assertThat(approval)
                .isEqualTo(new CorrectionApprovalOutcome.Rejected(CorrectionApprovalRejectionReason.SELF_APPROVAL));
    }

    @ならば("訂正 {int} は承認されて反映される")
    public void 承認されて反映される(int correctionNo) {
        assertThat(approval)
                .isInstanceOfSatisfying(
                        CorrectionApprovalOutcome.Approved.class,
                        approved -> assertThat(approved.correctionNo()).isEqualTo(correctionNo));
        assertThat(onlyTrackingRecord().corrections().get(correctionNo - 1).status())
                .isEqualTo(CorrectionStatus.APPLIED);
    }

    @ならば("実績 {int} の原実績の発生時刻は {string} のままで、効く発生時刻は {string} である")
    public void 原実績と効く値(int milestoneNo, String recorded, String effective) {
        TrackingRecord current = onlyTrackingRecord();
        assertThat(current.recordedMilestones().get(milestoneNo - 1).occurredAt())
                .isEqualTo(at(recorded));
        assertThat(current.milestones().get(milestoneNo - 1).occurredAt()).isEqualTo(at(effective));
    }

    @もし("別の追跡管理者が訂正 {int} を理由 {string} で却下する")
    public void 却下する(int correctionNo, String reason) {
        TrackingRecord current = onlyTrackingRecord();
        dismissal = commandService.dismissCorrection(
                current.trackingNumber(),
                correctionNo,
                current.aggregateVersion(),
                reason,
                AuthenticatedActorFixture.trackingManagerHandling(ANOTHER_MANAGER, current.shipperCompanyId()));
    }

    @ならば("訂正 {int} は却下されて理由 {string} が残る")
    public void 却下されて理由が残る(int correctionNo, String reason) {
        assertThat(dismissal)
                .isInstanceOfSatisfying(
                        CorrectionDismissalOutcome.Dismissed.class,
                        dismissed -> assertThat(dismissed.correctionNo()).isEqualTo(correctionNo));
        assertThat(onlyTrackingRecord()
                        .corrections()
                        .get(correctionNo - 1)
                        .dismissal()
                        .reason())
                .isEqualTo(reason);
    }

    @もし("追跡管理者が実績 {int} の下書きの場所を {string} に直す")
    public void 下書きの場所を直す(int milestoneNo, String location) {
        TrackingRecord current = onlyTrackingRecord();
        Milestone target = current.milestones().get(milestoneNo - 1);
        revision = commandService.reviseDraft(
                new ReviseDraftCommand(
                        current.trackingNumber(),
                        current.aggregateVersion(),
                        milestoneNo,
                        new CorrectedMilestoneValue(target.kind(), new Location(location), target.occurredAt())),
                AuthenticatedActorFixture.trackingManagerHandling(TRACKING_MANAGER, current.shipperCompanyId()));
    }

    @ならば("実績 {int} の下書きの修正 {int} が直した人と時刻 {string} を持って残る")
    public void 修正が残る(int milestoneNo, int revisionNo, String revisedAt) {
        assertThat(revision).isEqualTo(new DraftRevisionOutcome.Revised(milestoneNo));
        assertThat(onlyTrackingRecord().draftRevisions()).singleElement().satisfies(saved -> {
            assertThat(saved.revisionNo()).isEqualTo(revisionNo);
            assertThat(saved.revisedBy()).isEqualTo(TRACKING_MANAGER);
            assertThat(saved.revisedAt()).isEqualTo(at(revisedAt));
        });
    }

    @ならば("実績 {int} の取り込んだ場所は {string} のままで、効く場所は {string} である")
    public void 取り込んだ場所と効く場所(int milestoneNo, String recorded, String effective) {
        TrackingRecord current = onlyTrackingRecord();
        assertThat(current.recordedMilestones().get(milestoneNo - 1).location()).isEqualTo(new Location(recorded));
        assertThat(current.milestones().get(milestoneNo - 1).location()).isEqualTo(new Location(effective));
    }

    private Correction onlyCorrectionOf(int milestoneNo) {
        assertThat(onlyTrackingRecord().corrections())
                .singleElement()
                .satisfies(correction -> assertThat(correction.milestoneNo()).isEqualTo(milestoneNo));
        return onlyTrackingRecord().corrections().getFirst();
    }

    private TrackingRecord onlyTrackingRecord() {
        assertThat(trackingRecords.all()).hasSize(1);
        return trackingRecords.all().getFirst();
    }

    private static CorrectionRejectionReason reason(String name) {
        return switch (name) {
            case "理由がない" -> CorrectionRejectionReason.REASON_REQUIRED;
            default -> throw new IllegalArgumentException("未知の訂正の拒否の理由: " + name);
        };
    }

    private static UtcInstant at(String instant) {
        return new UtcInstant(Instant.parse(instant));
    }
}
