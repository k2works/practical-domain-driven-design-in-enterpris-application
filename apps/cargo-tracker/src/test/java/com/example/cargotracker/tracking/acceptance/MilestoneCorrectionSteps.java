package com.example.cargotracker.tracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.application.internal.commands.RegisterCorrectionCommand;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionRegistrationOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingRecordCommandService;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import java.time.Instant;
import java.util.UUID;

/** 主要実績の訂正の受入シナリオのステップ（US-13。Bolt 73）。 */
public class MilestoneCorrectionSteps {

    private static final UserId TRACKING_MANAGER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000073003"));

    private final InMemoryTrackingRecordRepository trackingRecords;
    private final TrackingRecordCommandService commandService;
    private CorrectionRegistrationOutcome outcome;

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
