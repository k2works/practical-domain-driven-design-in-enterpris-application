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
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionApprovalRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 実績の訂正の承認と反映（US-13 AC1・AC5、T-INV-01・03・06。Bolt 74。ADR-026）。 */
class TrackingRecordCorrectionApprovalTest {

    private static final UserId REGISTRANT = new UserId(UUID.fromString("00000000-0000-0000-0000-000000074001"));
    private static final UserId APPROVER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000074002"));
    private static final UtcInstant NOW = at("2026-11-20T00:00:00Z");

    @Test
    void 別の追跡管理者が承認すると訂正は反映済みになり原実績の値は残る() {
        TrackingRecord pending = corrected(
                register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                1,
                MilestoneKind.PICKUP,
                "2026-11-01T01:00:00Z");

        TrackingRecord after = approved(pending, 1).trackingRecord();

        assertThat(after.corrections()).singleElement().satisfies(correction -> {
            assertThat(correction.status()).isEqualTo(CorrectionStatus.APPLIED);
            assertThat(correction.approvedBy()).isEqualTo(APPROVER);
            assertThat(correction.approvedAt()).isEqualTo(NOW);
        });
        assertThat(after.recordedMilestones().getFirst().occurredAt()).isEqualTo(at("2026-11-01T02:00:00Z"));
        assertThat(after.milestones().getFirst().occurredAt()).isEqualTo(at("2026-11-01T01:00:00Z"));
        assertThat(after.milestones().getFirst().source())
                .isEqualTo(pending.milestones().getFirst().source());
        assertThat(after.aggregateVersion()).isEqualTo(pending.aggregateVersion());
    }

    @Test
    void 登録者本人の承認は拒否する() {
        TrackingRecord pending = corrected(
                register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                1,
                MilestoneKind.PICKUP,
                "2026-11-01T01:00:00Z");

        assertThat(pending.approveCorrection(1, REGISTRANT, NOW))
                .isEqualTo(new CorrectionApproval.Rejected(CorrectionApprovalRejectionReason.SELF_APPROVAL));
    }

    @Test
    void ない訂正と反映済みの訂正は承認できない() {
        TrackingRecord pending = corrected(
                register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                1,
                MilestoneKind.PICKUP,
                "2026-11-01T01:00:00Z");

        assertThat(pending.approveCorrection(2, APPROVER, NOW))
                .isEqualTo(new CorrectionApproval.Rejected(CorrectionApprovalRejectionReason.NOT_FOUND));
        assertThat(approved(pending, 1).trackingRecord().approveCorrection(1, APPROVER, NOW))
                .isEqualTo(new CorrectionApproval.Rejected(CorrectionApprovalRejectionReason.NOT_PENDING));
    }

    @Test
    void 取消済みの追跡の訂正は承認できない() {
        // 下書きだけの追跡は取り消せるが訂正できないので、取消済みの状態は組み立てて作る
        TrackingRecord pending = corrected(
                register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                1,
                MilestoneKind.PICKUP,
                "2026-11-01T01:00:00Z");

        assertThat(CancelledTrackingRecords.cancelled(pending).approveCorrection(1, APPROVER, NOW))
                .isEqualTo(new CorrectionApproval.Rejected(CorrectionApprovalRejectionReason.BOOKING_CANCELLED));
    }

    @Test
    void 完了した追跡の訂正は別の追跡管理者の承認で反映し原記録と訂正の記録が残って完了のまま() {
        TrackingRecord pending = corrected(delivered(), 1, MilestoneKind.PICKUP, "2026-11-01T01:00:00Z");

        CorrectionApproval.Approved approval = approved(pending, 1);

        TrackingRecord after = approval.trackingRecord();
        assertThat(after.corrections()).singleElement().satisfies(correction -> {
            assertThat(correction.status()).isEqualTo(CorrectionStatus.APPLIED);
            assertThat(correction.approvedBy()).isEqualTo(APPROVER);
        });
        assertThat(after.recordedMilestones().getFirst().occurredAt()).isEqualTo(at("2026-11-01T02:00:00Z"));
        assertThat(after.milestones().getFirst().occurredAt()).isEqualTo(at("2026-11-01T01:00:00Z"));
        assertThat(after.currentStatus()).isEqualTo(TrackingStatus.DELIVERED);
        assertThat(after.completed()).isTrue();
        assertThat(after.nextExpectedAt()).isEmpty();
        assertThat(approval.pickupAdopted()).isEmpty();
        assertThat(approval.deliveryConfirmed()).isEmpty();
        assertThat(approval.placedUnderReview()).isEmpty();
    }

    @Test
    void 完了した追跡でも登録者本人の承認は拒否する() {
        TrackingRecord pending = corrected(delivered(), 1, MilestoneKind.PICKUP, "2026-11-01T01:00:00Z");

        assertThat(pending.approveCorrection(1, REGISTRANT, NOW))
                .isEqualTo(new CorrectionApproval.Rejected(CorrectionApprovalRejectionReason.SELF_APPROVAL));
    }

    @Test
    void 引渡しの時刻の訂正は反映するが引渡しは知らせ直さない() {
        TrackingRecord pending = corrected(delivered(), 2, MilestoneKind.DELIVERY, "2026-11-05T01:00:00Z");

        CorrectionApproval.Approved approval = approved(pending, 1);

        assertThat(approval.trackingRecord().milestones().get(1).occurredAt()).isEqualTo(at("2026-11-05T01:00:00Z"));
        assertThat(approval.deliveryConfirmed()).isEmpty();
    }

    @Test
    void 完了した追跡の訂正で確認中になっても完了のままでもう一度の訂正で確認中から出る() {
        TrackingRecord three = register(
                register(
                        register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                        MilestoneKind.DEPARTURE,
                        "2026-11-03T02:00:00Z"),
                MilestoneKind.DELIVERY,
                "2026-11-05T02:00:00Z");

        CorrectionApproval.Approved wrong =
                approved(corrected(three, 2, MilestoneKind.DEPARTURE, "2026-11-06T02:00:00Z"), 1);

        assertThat(wrong.trackingRecord().currentStatus()).isEqualTo(TrackingStatus.UNDER_REVIEW);
        assertThat(wrong.trackingRecord().milestones())
                .extracting(Milestone::state)
                .containsExactly(MilestoneState.ADOPTED, MilestoneState.UNDER_REVIEW, MilestoneState.ADOPTED);
        assertThat(wrong.trackingRecord().completed()).isTrue();
        assertThat(wrong.placedUnderReview()).isPresent();

        CorrectionApproval.Approved fixed =
                approved(corrected(wrong.trackingRecord(), 2, MilestoneKind.DEPARTURE, "2026-11-04T02:00:00Z"), 2);

        assertThat(fixed.trackingRecord().currentStatus()).isEqualTo(TrackingStatus.DELIVERED);
        assertThat(fixed.trackingRecord().underReviewReason()).isEmpty();
    }

    @Test
    void 採用の集荷がなくなる訂正は承認できない() {
        TrackingRecord pending = corrected(
                register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                1,
                MilestoneKind.RECEIPT_AT_ORIGIN,
                "2026-11-01T02:00:00Z");

        assertThat(pending.approveCorrection(1, APPROVER, NOW))
                .isEqualTo(new CorrectionApproval.Rejected(CorrectionApprovalRejectionReason.REMOVES_PICKUP));
    }

    @Test
    void 採用の集荷がほかに残れば集荷の種類を直せる() {
        TrackingRecord two = register(
                register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                MilestoneKind.PICKUP,
                "2026-11-01T03:00:00Z");
        TrackingRecord pending = corrected(two, 2, MilestoneKind.RECEIPT_AT_ORIGIN, "2026-11-01T03:00:00Z");

        assertThat(pending.approveCorrection(1, APPROVER, NOW)).isInstanceOf(CorrectionApproval.Approved.class);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "引渡しの種類を到着に直す, ARRIVAL, 2026-11-05T02:00:00Z",
        "引渡しの時刻を集荷より前に直して引渡しが確認中になる, DELIVERY, 2026-10-31T02:00:00Z"
    })
    void 完了を取り消す訂正は拒否する(String name, MilestoneKind kind, String occurredAt) {
        TrackingRecord pending = corrected(delivered(), 2, kind, occurredAt);

        assertThat(pending.approveCorrection(1, APPROVER, NOW))
                .isEqualTo(new CorrectionApproval.Rejected(CorrectionApprovalRejectionReason.REMOVES_DELIVERY));
    }

    @Test
    void 確認中の実績の訂正を承認すると確認中から出て集荷なら予約に知らせる() {
        // 到着の後の時刻の集荷は時系列に反するので確認中になる（D-124）
        TrackingRecord underReview = register(
                register(start(), MilestoneKind.ARRIVAL, "2026-11-10T02:00:00Z"),
                MilestoneKind.PICKUP,
                "2026-11-11T02:00:00Z");
        assertThat(underReview.currentStatus()).isEqualTo(TrackingStatus.UNDER_REVIEW);
        TrackingRecord pending = corrected(underReview, 2, MilestoneKind.PICKUP, "2026-11-01T02:00:00Z");

        CorrectionApproval.Approved approval = approved(pending, 1);

        assertThat(approval.trackingRecord().currentStatus()).isEqualTo(TrackingStatus.ARRIVED_AT_DESTINATION);
        assertThat(approval.trackingRecord().underReviewReason()).isEmpty();
        assertThat(approval.trackingRecord().milestones().get(1).state()).isEqualTo(MilestoneState.ADOPTED);
        assertThat(approval.pickupAdopted()).hasValueSatisfying(event -> {
            assertThat(event.milestoneNo()).isEqualTo(2);
            assertThat(event.occurredAt()).isEqualTo(at("2026-11-01T02:00:00Z"));
            assertThat(event.operator()).isEqualTo(APPROVER.value());
        });
        assertThat(approval.placedUnderReview()).isEmpty();
    }

    @Test
    void 採用の側の誤りを訂正すると確認中の実績も判定し直して確認中から出る() {
        // 誤っているのは到着の時刻。集荷の値は正しいので、集荷は訂正できない（値が今と同じ）
        TrackingRecord underReview = register(
                register(start(), MilestoneKind.ARRIVAL, "2026-11-01T01:00:00Z"),
                MilestoneKind.PICKUP,
                "2026-11-02T02:00:00Z");
        TrackingRecord pending = corrected(underReview, 1, MilestoneKind.ARRIVAL, "2026-11-10T02:00:00Z");

        CorrectionApproval.Approved approval = approved(pending, 1);

        assertThat(approval.trackingRecord().milestones())
                .extracting(Milestone::state)
                .containsExactly(MilestoneState.ADOPTED, MilestoneState.ADOPTED);
        assertThat(approval.trackingRecord().currentStatus()).isEqualTo(TrackingStatus.ARRIVED_AT_DESTINATION);
        assertThat(approval.pickupAdopted()).isPresent();
    }

    @Test
    void 訂正の値が時系列に反すれば確認中になり確認中に入ったことを知らせる() {
        TrackingRecord two = register(
                register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                MilestoneKind.DEPARTURE,
                "2026-11-03T02:00:00Z");
        TrackingRecord pending = corrected(two, 2, MilestoneKind.DEPARTURE, "2026-10-31T02:00:00Z");

        CorrectionApproval.Approved approval = approved(pending, 1);

        assertThat(approval.trackingRecord().currentStatus()).isEqualTo(TrackingStatus.UNDER_REVIEW);
        assertThat(approval.trackingRecord().milestones().get(1).state()).isEqualTo(MilestoneState.UNDER_REVIEW);
        assertThat(approval.placedUnderReview())
                .hasValueSatisfying(event -> assertThat(event.milestoneNo()).isEqualTo(2));
    }

    @Test
    void すでに採用の集荷の時刻だけの訂正は予約に知らせ直さない() {
        TrackingRecord pending = corrected(
                register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                1,
                MilestoneKind.PICKUP,
                "2026-11-01T01:00:00Z");

        CorrectionApproval.Approved approval = approved(pending, 1);

        assertThat(approval.pickupAdopted()).isEmpty();
        assertThat(approval.deliveryConfirmed()).isEmpty();
    }

    @Test
    void 引渡しに直すと引渡しを知らせる() {
        TrackingRecord arrived = register(start(), MilestoneKind.ARRIVAL, "2026-11-10T02:00:00Z");
        TrackingRecord pending = corrected(arrived, 1, MilestoneKind.DELIVERY, "2026-11-10T02:00:00Z");

        CorrectionApproval.Approved approval = approved(pending, 1);

        assertThat(approval.deliveryConfirmed()).isPresent();
        assertThat(approval.trackingRecord().currentStatus()).isEqualTo(TrackingStatus.DELIVERED);
        assertThat(approval.trackingRecord().nextExpectedAt()).isEmpty();
    }

    @Test
    void 反映の後は荷主の表示と最新の到着見込みと次の訂正が訂正の値を使う() {
        TrackingRecord arrived = register(start(), MilestoneKind.ARRIVAL, "2026-11-10T02:00:00Z");
        Location destination = arrived.schedule().legs().getLast().discharge();
        TrackingRecord pending = ((CorrectionRegistration.Registered) arrived.registerCorrection(
                        1,
                        new CorrectedMilestoneValue(MilestoneKind.ARRIVAL, destination, at("2026-11-12T02:00:00Z")),
                        "到着の記録の誤り",
                        REGISTRANT,
                        NOW))
                .trackingRecord();

        TrackingRecord after = approved(pending, 1).trackingRecord();

        assertThat(after.customerView().milestones())
                .singleElement()
                .satisfies(milestone -> assertThat(milestone.occurredAt()).isEqualTo(at("2026-11-12T02:00:00Z")));
        assertThat(after.latestEta()).isEqualTo(at("2026-11-12T02:00:00Z"));
        // 次の訂正は、今の値（訂正の後の値）と同じなら拒否し、原実績の値に戻す訂正は受け付ける
        assertThat(after.registerCorrection(
                        1,
                        new CorrectedMilestoneValue(MilestoneKind.ARRIVAL, destination, at("2026-11-12T02:00:00Z")),
                        "同じ値",
                        REGISTRANT,
                        NOW))
                .isEqualTo(new CorrectionRegistration.Rejected(CorrectionRejectionReason.UNCHANGED));
        assertThat(after.registerCorrection(
                        1,
                        new CorrectedMilestoneValue(
                                MilestoneKind.ARRIVAL, new Location("JPTYO"), at("2026-11-10T02:00:00Z")),
                        "元に戻す",
                        REGISTRANT,
                        NOW))
                .isInstanceOf(CorrectionRegistration.Registered.class);
    }

    @Test
    void 同じ実績の2回目の訂正は後の訂正の値が効く() {
        TrackingRecord first = approved(
                        corrected(
                                register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                                1,
                                MilestoneKind.PICKUP,
                                "2026-11-01T01:00:00Z"),
                        1)
                .trackingRecord();

        TrackingRecord second = approved(corrected(first, 1, MilestoneKind.PICKUP, "2026-11-01T00:30:00Z"), 2)
                .trackingRecord();

        assertThat(second.milestones().getFirst().occurredAt()).isEqualTo(at("2026-11-01T00:30:00Z"));
        assertThat(second.corrections())
                .extracting(Correction::status)
                .containsExactly(CorrectionStatus.APPLIED, CorrectionStatus.APPLIED);
    }

    @Test
    void 反映の影響は承認せずに確かめられる() {
        TrackingRecord pending = corrected(
                register(start(), MilestoneKind.ARRIVAL, "2026-11-10T02:00:00Z"),
                1,
                MilestoneKind.DELIVERY,
                "2026-11-10T02:00:00Z");

        assertThat(pending.previewCorrection(1)).isInstanceOfSatisfying(CorrectionApproval.Approved.class, preview -> {
            assertThat(preview.trackingRecord().currentStatus()).isEqualTo(TrackingStatus.DELIVERED);
            assertThat(preview.deliveryConfirmed()).isPresent();
        });
        assertThat(pending.currentStatus()).isEqualTo(TrackingStatus.ARRIVED_AT_DESTINATION);
    }

    /** 集荷と引渡しを採用して完了した追跡。 */
    private static TrackingRecord delivered() {
        return register(
                register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                MilestoneKind.DELIVERY,
                "2026-11-05T02:00:00Z");
    }

    private static CorrectionApproval.Approved approved(TrackingRecord pending, int correctionNo) {
        CorrectionApproval approval = pending.approveCorrection(correctionNo, APPROVER, NOW);
        assertThat(approval).isInstanceOf(CorrectionApproval.Approved.class);
        return (CorrectionApproval.Approved) approval;
    }

    private static TrackingRecord corrected(
            TrackingRecord current, int milestoneNo, MilestoneKind kind, String occurredAt) {
        CorrectionRegistration registration = current.registerCorrection(
                milestoneNo,
                new CorrectedMilestoneValue(kind, new Location("JPTYO"), at(occurredAt)),
                "記録の誤り",
                REGISTRANT,
                NOW);
        assertThat(registration).isInstanceOf(CorrectionRegistration.Registered.class);
        return ((CorrectionRegistration.Registered) registration).trackingRecord();
    }

    private static TrackingRecord start() {
        return TrackingRecord.start(TRACKING_NUMBER, BOOKING_ID, SHIPPER, CONSIGNEE, schedule(), STARTED_AT)
                .trackingRecord();
    }

    private static TrackingRecord register(TrackingRecord current, MilestoneKind kind, String occurredAt) {
        return current.registerMilestone(
                        kind,
                        new Location("JPTYO"),
                        at(occurredAt),
                        new Source(SourceKind.FIELD_RECORD, "F-" + occurredAt + kind, at(occurredAt)),
                        REGISTRANT,
                        NOW)
                .trackingRecord();
    }
}
