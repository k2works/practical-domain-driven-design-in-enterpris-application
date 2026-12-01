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
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalMilestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalOrigin;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 実績の訂正の登録（US-13 AC1〜AC3、T-INV-01・06。Bolt 73）。 */
class TrackingRecordCorrectionTest {

    private static final UserId MANAGER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000073001"));
    private static final UtcInstant NOW = at("2026-11-02T00:00:00Z");
    private static final CorrectedMilestoneValue LATER_PICKUP = value(MilestoneKind.PICKUP, "2026-11-01T02:30:00Z");

    @Test
    void 訂正を登録すると承認待ちの訂正が原実績に関連付く() {
        TrackingRecord pickedUp = pickedUp();

        assertThat(pickedUp.registerCorrection(1, LATER_PICKUP, "時刻の誤り", MANAGER, NOW))
                .isInstanceOfSatisfying(CorrectionRegistration.Registered.class, registered -> {
                    assertThat(registered.correction())
                            .isEqualTo(new Correction(
                                    1,
                                    1,
                                    LATER_PICKUP,
                                    "時刻の誤り",
                                    CorrectionStatus.PENDING_APPROVAL,
                                    MANAGER,
                                    NOW,
                                    null,
                                    null));
                    assertThat(registered.trackingRecord().corrections()).containsExactly(registered.correction());
                });
    }

    @Test
    void 訂正を登録しても原実績と現在状態と荷主の表示と版は変わらない() {
        TrackingRecord pickedUp = pickedUp();

        TrackingRecord after = registered(pickedUp, 1, LATER_PICKUP);

        assertThat(after.milestones()).isEqualTo(pickedUp.milestones());
        assertThat(after.currentStatus()).isEqualTo(pickedUp.currentStatus());
        assertThat(after.latestEta()).isEqualTo(pickedUp.latestEta());
        assertThat(after.customerView()).isEqualTo(pickedUp.customerView());
        assertThat(after.aggregateVersion()).isEqualTo(pickedUp.aggregateVersion());
        assertThat(pickedUp.corrections()).isEmpty();
    }

    @Test
    void 確認中の実績も訂正できる() {
        // 到着の後の時刻の集荷は時系列に反するので確認中になる（T-INV-03）。訂正は確認中から出る道（D-124）
        TrackingRecord underReview = register(
                register(start(), MilestoneKind.ARRIVAL, "2026-11-01T02:00:00Z"),
                MilestoneKind.PICKUP,
                "2026-11-01T03:00:00Z");
        assertThat(underReview.milestones().get(1).state()).isEqualTo(MilestoneState.UNDER_REVIEW);

        assertThat(underReview.registerCorrection(
                        2, value(MilestoneKind.PICKUP, "2026-11-01T01:00:00Z"), "時刻の誤り", MANAGER, NOW))
                .isInstanceOf(CorrectionRegistration.Registered.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "　"})
    void 理由がなければ拒否する(String reason) {
        assertRejected(pickedUp(), 1, LATER_PICKUP, reason, CorrectionRejectionReason.REASON_REQUIRED);
    }

    @Test
    void 理由は4000文字まで受け付けて4001文字は拒否する() {
        assertThat(pickedUp().registerCorrection(1, LATER_PICKUP, "あ".repeat(4000), MANAGER, NOW))
                .isInstanceOf(CorrectionRegistration.Registered.class);
        assertRejected(pickedUp(), 1, LATER_PICKUP, "あ".repeat(4001), CorrectionRejectionReason.REASON_TOO_LONG);
    }

    @Test
    void 種類と場所と発生時刻がどれも今と同じ訂正は拒否する() {
        assertRejected(
                pickedUp(),
                1,
                value(MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"),
                "誤り",
                CorrectionRejectionReason.UNCHANGED);
    }

    @Test
    void 種類だけか場所だけを変える訂正は受け付ける() {
        assertThat(pickedUp()
                        .registerCorrection(
                                1, value(MilestoneKind.RECEIPT_AT_ORIGIN, "2026-11-01T02:00:00Z"), "誤り", MANAGER, NOW))
                .isInstanceOf(CorrectionRegistration.Registered.class);
        assertThat(pickedUp()
                        .registerCorrection(
                                1,
                                new CorrectedMilestoneValue(
                                        MilestoneKind.PICKUP, new Location("KRPUS"), at("2026-11-01T02:00:00Z")),
                                "誤り",
                                MANAGER,
                                NOW))
                .isInstanceOf(CorrectionRegistration.Registered.class);
    }

    @Test
    void 発生時刻は登録の時刻と同じまで受け付けて後は拒否する() {
        assertThat(pickedUp()
                        .registerCorrection(1, value(MilestoneKind.PICKUP, "2026-11-01T23:59:59Z"), "誤り", MANAGER, NOW))
                .isInstanceOf(CorrectionRegistration.Registered.class);
        assertThat(pickedUp()
                        .registerCorrection(1, value(MilestoneKind.PICKUP, "2026-11-02T00:00:00Z"), "誤り", MANAGER, NOW))
                .isInstanceOf(CorrectionRegistration.Registered.class);
        assertRejected(
                pickedUp(),
                1,
                value(MilestoneKind.PICKUP, "2026-11-02T00:00:01Z"),
                "誤り",
                CorrectionRejectionReason.OCCURRED_IN_FUTURE);
    }

    @Test
    void ない実績の訂正は拒否する() {
        assertRejected(pickedUp(), 2, LATER_PICKUP, "誤り", CorrectionRejectionReason.MILESTONE_NOT_FOUND);
    }

    @Test
    void 下書きの実績は訂正できない() {
        UtcInstant acquired = at("2026-11-01T02:00:00Z");
        TrackingRecord draft = ((ExternalMilestoneReceipt.Received) start().receiveExternalMilestone(
                                new ExternalMilestone(
                                        TRACKING_NUMBER,
                                        MilestoneKind.PICKUP,
                                        new Location("JPTYO"),
                                        acquired,
                                        new Source(SourceKind.EXTERNAL_RECORD, "rr-73", acquired),
                                        new ExternalOrigin(UUID.randomUUID(), "MS-73", acquired),
                                        MANAGER),
                                NOW))
                .trackingRecord();

        assertRejected(draft, 1, LATER_PICKUP, "誤り", CorrectionRejectionReason.NOT_CORRECTABLE_STATE);
    }

    @Test
    void 取消済みの追跡の訂正は拒否する() {
        TrackingRecord cancelled = ((TrackingCancellation.Cancelled) start().cancelBeforePickup()).trackingRecord();

        assertRejected(cancelled, 1, LATER_PICKUP, "誤り", CorrectionRejectionReason.BOOKING_CANCELLED);
    }

    @Test
    void 同じ実績に承認待ちがあれば次の訂正は拒否しほかの実績の訂正は受け付ける() {
        TrackingRecord two = register(pickedUp(), MilestoneKind.DEPARTURE, "2026-11-01T04:00:00Z");
        TrackingRecord first = registered(two, 1, LATER_PICKUP);

        assertRejected(
                first,
                1,
                value(MilestoneKind.PICKUP, "2026-11-01T02:45:00Z"),
                "別の誤り",
                CorrectionRejectionReason.PENDING_EXISTS);
        assertThat(first.registerCorrection(
                        2, value(MilestoneKind.DEPARTURE, "2026-11-01T05:00:00Z"), "誤り", MANAGER, NOW))
                .isInstanceOfSatisfying(
                        CorrectionRegistration.Registered.class,
                        registered -> assertThat(registered.correction().correctionNo())
                                .isEqualTo(2));
    }

    @Test
    void 訂正はほかの操作の後も残る() {
        TrackingRecord corrected = registered(pickedUp(), 1, LATER_PICKUP);

        assertThat(register(corrected, MilestoneKind.DEPARTURE, "2026-11-01T04:00:00Z")
                        .corrections())
                .isEqualTo(corrected.corrections());
    }

    private static void assertRejected(
            TrackingRecord current,
            int milestoneNo,
            CorrectedMilestoneValue value,
            String reason,
            CorrectionRejectionReason expected) {
        assertThat(current.registerCorrection(milestoneNo, value, reason, MANAGER, NOW))
                .isEqualTo(new CorrectionRegistration.Rejected(expected));
    }

    private static TrackingRecord registered(TrackingRecord current, int milestoneNo, CorrectedMilestoneValue value) {
        return ((CorrectionRegistration.Registered)
                        current.registerCorrection(milestoneNo, value, "時刻の誤り", MANAGER, NOW))
                .trackingRecord();
    }

    private static CorrectedMilestoneValue value(MilestoneKind kind, String occurredAt) {
        return new CorrectedMilestoneValue(kind, new Location("JPTYO"), at(occurredAt));
    }

    private static TrackingRecord pickedUp() {
        return register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z");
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
                        new Source(SourceKind.FIELD_RECORD, "F-" + kind, at(occurredAt)),
                        MANAGER,
                        NOW)
                .trackingRecord();
    }
}
