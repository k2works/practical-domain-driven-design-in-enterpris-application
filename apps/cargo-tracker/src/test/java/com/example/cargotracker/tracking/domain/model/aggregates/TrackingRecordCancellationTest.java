package com.example.cargotracker.tracking.domain.model.aggregates;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.BOOKING_ID;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.CONSIGNEE;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.SHIPPER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.STARTED_AT;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.at;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.schedule;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackedBookingStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 予約の取消しの反映（ADR-024、B-INV-06、T-INV-04。Bolt 65）。 */
class TrackingRecordCancellationTest {

    private static final UserId REGISTRANT = new UserId(UUID.fromString("00000000-0000-0000-0000-000000065001"));

    @Test
    void 実績がなければ予約状態を取消済みにしてほかは変えない() {
        TrackingRecord started = start();

        assertThat(started.cancelBeforePickup())
                .isInstanceOfSatisfying(TrackingCancellation.Cancelled.class, cancelled -> {
                    TrackingRecord record = cancelled.trackingRecord();
                    assertThat(record.bookingStatus()).isEqualTo(TrackedBookingStatus.CANCELLED);
                    assertThat(record.currentStatus()).isEqualTo(started.currentStatus());
                    assertThat(record.milestones()).isEmpty();
                    assertThat(record.aggregateVersion()).isEqualTo(started.aggregateVersion());
                });
    }

    @Test
    void 取消済みの追跡には実績を登録できずもう一度の取消しは何もしない() {
        TrackingRecord cancelled = ((TrackingCancellation.Cancelled) start().cancelBeforePickup()).trackingRecord();

        assertThatThrownBy(() -> register(cancelled, MilestoneKind.PICKUP, "2026-11-01T02:00:00Z"))
                .isInstanceOf(MilestoneRegistrationRejected.class);
        assertThat(cancelled.cancelBeforePickup()).isEqualTo(new TrackingCancellation.AlreadyCancelled());
    }

    @Test
    void 採用済みの実績があれば取り消さない() {
        TrackingRecord pickedUp = register(start(), MilestoneKind.PICKUP, "2026-11-01T02:00:00Z");

        assertThat(pickedUp.cancelBeforePickup()).isEqualTo(new TrackingCancellation.CargoMoved());
    }

    @Test
    void 確認中の実績があれば取り消さない() {
        // 到着の後の時刻の集荷は時系列に反するので確認中になる（T-INV-03）
        TrackingRecord underReview = register(
                register(start(), MilestoneKind.ARRIVAL, "2026-11-01T02:00:00Z"),
                MilestoneKind.PICKUP,
                "2026-11-01T03:00:00Z");
        assertThat(underReview.milestones())
                .anySatisfy(milestone -> assertThat(milestone.state()).isEqualTo(MilestoneState.UNDER_REVIEW));

        assertThat(underReview.cancelBeforePickup()).isEqualTo(new TrackingCancellation.CargoMoved());
    }

    private static TrackingRecord start() {
        return TrackingRecord.start(TRACKING_NUMBER, BOOKING_ID, SHIPPER, CONSIGNEE, schedule(), STARTED_AT)
                .trackingRecord();
    }

    private static TrackingRecord register(TrackingRecord record, MilestoneKind kind, String occurredAt) {
        return record.registerMilestone(
                        kind,
                        new Location("JPTYO"),
                        at(occurredAt),
                        new Source(SourceKind.FIELD_RECORD, "F-" + kind, at(occurredAt)),
                        REGISTRANT,
                        at("2026-11-02T00:00:00Z"))
                .trackingRecord();
    }
}
