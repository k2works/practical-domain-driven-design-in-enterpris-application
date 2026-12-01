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
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionApprovalRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissal;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissalRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 実績の訂正の却下（Bolt 74-1、台帳 D-181）。 */
class TrackingRecordCorrectionDismissalTest {

    private static final UserId REGISTRANT = new UserId(UUID.fromString("00000000-0000-0000-0000-000000741001"));
    private static final UserId ANOTHER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000741002"));
    private static final UtcInstant NOW = at("2026-11-20T00:00:00Z");

    @Test
    void 理由を付けて却下すると訂正は却下になり却下の記録を持つ() {
        TrackingRecord pending = pending(pickedUp());

        assertThat(pending.dismissCorrection(1, ANOTHER, "元の記録が正しい", NOW))
                .isInstanceOfSatisfying(CorrectionDismissalResult.Dismissed.class, dismissed -> {
                    assertThat(dismissed.correction().status()).isEqualTo(CorrectionStatus.REJECTED);
                    assertThat(dismissed.correction().dismissal())
                            .isEqualTo(new CorrectionDismissal(ANOTHER, NOW, "元の記録が正しい"));
                    assertThat(dismissed.correction().approvedBy()).isNull();
                    assertThat(dismissed.trackingRecord().corrections()).containsExactly(dismissed.correction());
                });
    }

    @Test
    void 却下しても値と現在状態と荷主の表示は変わらず同じ実績に次の訂正を登録できる() {
        TrackingRecord pending = pending(pickedUp());

        TrackingRecord after = dismissed(pending, ANOTHER);

        assertThat(after.milestones()).isEqualTo(pending.milestones());
        assertThat(after.currentStatus()).isEqualTo(pending.currentStatus());
        assertThat(after.latestEta()).isEqualTo(pending.latestEta());
        assertThat(after.customerView()).isEqualTo(pending.customerView());
        assertThat(after.aggregateVersion()).isEqualTo(pending.aggregateVersion());
        assertThat(after.correctionBlocker(1)).isEmpty();
        assertThat(pending(after).corrections()).hasSize(2);
    }

    @Test
    void 登録した本人も却下できる() {
        assertThat(pending(pickedUp()).dismissCorrection(1, REGISTRANT, "入力の誤り", NOW))
                .isInstanceOf(CorrectionDismissalResult.Dismissed.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "　"})
    void 理由がなければ却下しない(String reason) {
        assertThat(pending(pickedUp()).dismissCorrection(1, ANOTHER, reason, NOW))
                .isEqualTo(new CorrectionDismissalResult.Refused(CorrectionDismissalRefusal.REASON_REQUIRED));
    }

    @Test
    void 理由は4000文字まで受け付けて4001文字は拒否する() {
        assertThat(pending(pickedUp()).dismissCorrection(1, ANOTHER, "あ".repeat(4000), NOW))
                .isInstanceOf(CorrectionDismissalResult.Dismissed.class);
        assertThat(pending(pickedUp()).dismissCorrection(1, ANOTHER, "あ".repeat(4001), NOW))
                .isEqualTo(new CorrectionDismissalResult.Refused(CorrectionDismissalRefusal.REASON_TOO_LONG));
    }

    @Test
    void ない訂正と判断済みの訂正は却下できない() {
        TrackingRecord after = dismissed(pending(pickedUp()), ANOTHER);

        assertThat(after.dismissCorrection(2, ANOTHER, "理由", NOW))
                .isEqualTo(new CorrectionDismissalResult.Refused(CorrectionDismissalRefusal.NOT_FOUND));
        assertThat(after.dismissCorrection(1, ANOTHER, "理由", NOW))
                .isEqualTo(new CorrectionDismissalResult.Refused(CorrectionDismissalRefusal.NOT_PENDING));
        assertThat(after.approveCorrection(1, ANOTHER, NOW))
                .isEqualTo(new CorrectionApproval.Rejected(CorrectionApprovalRejectionReason.NOT_PENDING));
    }

    @Test
    void 取消済みと完了した追跡の承認待ちも却下できる() {
        TrackingRecord delivered = register(pickedUp(), MilestoneKind.DELIVERY, "2026-11-05T02:00:00Z");

        assertThat(pending(delivered).dismissCorrection(1, ANOTHER, "理由", NOW))
                .isInstanceOf(CorrectionDismissalResult.Dismissed.class);
        assertThat(CancelledTrackingRecords.cancelled(pending(pickedUp())).dismissCorrection(1, ANOTHER, "理由", NOW))
                .isInstanceOf(CorrectionDismissalResult.Dismissed.class);
    }

    private static TrackingRecord dismissed(TrackingRecord pending, UserId by) {
        return ((CorrectionDismissalResult.Dismissed) pending.dismissCorrection(1, by, "元の記録が正しい", NOW))
                .trackingRecord();
    }

    private static TrackingRecord pending(TrackingRecord current) {
        return ((CorrectionRegistration.Registered) current.registerCorrection(
                        1,
                        new CorrectedMilestoneValue(
                                MilestoneKind.PICKUP, new Location("KRPUS"), at("2026-11-01T02:00:00Z")),
                        "誤り",
                        REGISTRANT,
                        NOW))
                .trackingRecord();
    }

    private static TrackingRecord pickedUp() {
        return register(
                TrackingRecord.start(TRACKING_NUMBER, BOOKING_ID, SHIPPER, CONSIGNEE, schedule(), STARTED_AT)
                        .trackingRecord(),
                MilestoneKind.PICKUP,
                "2026-11-01T02:00:00Z");
    }

    private static TrackingRecord register(TrackingRecord current, MilestoneKind kind, String occurredAt) {
        return current.registerMilestone(
                        kind,
                        new Location("JPTYO"),
                        at(occurredAt),
                        new Source(SourceKind.FIELD_RECORD, "F-" + kind, at(occurredAt)),
                        REGISTRANT,
                        NOW)
                .trackingRecord();
    }
}
