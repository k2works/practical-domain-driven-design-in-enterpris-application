package com.example.cargotracker.tracking.domain.model.aggregates;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.BOOKING_ID;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.CONSIGNEE;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.SHIPPER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.STARTED_AT;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.at;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.leg;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.schedule;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.Schedule;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 再設計で確定した新しい経路版への予定の置き換え（US-08 AC1、T-INV-08・T-INV-10。Bolt 84-3）。新しい経路版の区間の列は、実行済みの区間を変えずに
 * 未実行の区間だけを置き換えたもの。採用済みの出発の実績がある区間まで残し、予定と当初の到着予定を新しくする。実績は変えない。
 */
class TrackingRecordScheduleReassignmentTest {

    private static final UserId REGISTRANT = new UserId(UUID.fromString("00000000-0000-0000-0000-000000084301"));

    /** 区間 1（V100）は変えず、区間 2 を V300 に切り替えた新しい経路版（経路版 2）。到着は 2026-11-20。 */
    private static Schedule redesigned() {
        return new Schedule(
                "RC-2026-0001",
                2,
                List.of(
                        leg("V100", "JPTYO", "KRPUS", "2026-11-01T00:00:00Z", "2026-11-03T00:00:00Z"),
                        leg("V300", "KRPUS", "USLAX", "2026-11-05T00:00:00Z", "2026-11-20T00:00:00Z")));
    }

    @Test
    void 実績のない追跡は新しい経路版の区間に置き換わり当初の到着予定と最新の見込みが新しくなる() {
        TrackingRecord started = start();

        ScheduleReassignmentChange change = started.reassignSchedule("RC-2026-0001", 1, redesigned());

        TrackingRecord changed = ((ScheduleReassignmentChange.Changed) change).trackingRecord();
        assertThat(changed.schedule()).isEqualTo(redesigned());
        assertThat(changed.originalEta()).isEqualTo(at("2026-11-20T00:00:00Z"));
        assertThat(changed.latestEta()).isEqualTo(at("2026-11-20T00:00:00Z"));
        assertThat(changed.milestones()).isEmpty();
        assertThat(changed.aggregateVersion()).isEqualTo(started.aggregateVersion());
    }

    @Test
    void 採用済みの出発の実績がある区間は残り実績は変わらない() {
        TrackingRecord departed = register(start(), MilestoneKind.DEPARTURE, "JPTYO", "2026-11-01T01:00:00Z");

        TrackingRecord changed = ((ScheduleReassignmentChange.Changed)
                        departed.reassignSchedule("RC-2026-0001", 1, redesigned()))
                .trackingRecord();

        assertThat(changed.schedule().legs().getFirst())
                .isEqualTo(departed.schedule().legs().getFirst());
        assertThat(changed.schedule().legs().getLast().voyageNumber()).isEqualTo("V300");
        assertThat(changed.milestones()).isEqualTo(departed.milestones());
        assertThat(changed.currentStatus()).isEqualTo(departed.currentStatus());
    }

    @Test
    void 出発の実績のある区間が新しい経路版で変わっていれば置き換えない() {
        TrackingRecord departed = register(start(), MilestoneKind.DEPARTURE, "JPTYO", "2026-11-01T01:00:00Z");
        Schedule changedFirstLeg = new Schedule(
                "RC-2026-0001",
                2,
                List.of(
                        leg("V101", "JPTYO", "KRPUS", "2026-11-02T00:00:00Z", "2026-11-04T00:00:00Z"),
                        leg("V300", "KRPUS", "USLAX", "2026-11-05T00:00:00Z", "2026-11-20T00:00:00Z")));

        assertThat(departed.reassignSchedule("RC-2026-0001", 1, changedFirstLeg))
                .isEqualTo(new ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal.EXECUTED_LEG_CHANGED));
    }

    @Test
    void 同じ経路版の再通知は何もしない() {
        TrackingRecord changed = ((ScheduleReassignmentChange.Changed)
                        start().reassignSchedule("RC-2026-0001", 1, redesigned()))
                .trackingRecord();

        assertThat(changed.reassignSchedule("RC-2026-0001", 1, redesigned()))
                .isEqualTo(new ScheduleReassignmentChange.Unchanged());
    }

    @Test
    void 差し替え前の経路版が現在の予定と違えば置き換えない() {
        assertThat(start().reassignSchedule("RC-2026-0001", 5, redesigned()))
                .isEqualTo(
                        new ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal.PREVIOUS_VERSION_MISMATCH));
        assertThat(start().reassignSchedule("RC-9999-0001", 1, redesigned()))
                .isEqualTo(
                        new ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal.PREVIOUS_VERSION_MISMATCH));
    }

    @Test
    void 取消済みの追跡と完了した追跡は置き換えない() {
        TrackingRecord cancelled = ((TrackingCancellation.Cancelled) start().cancelBeforePickup()).trackingRecord();
        assertThat(cancelled.reassignSchedule("RC-2026-0001", 1, redesigned()))
                .isEqualTo(new ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal.BOOKING_CANCELLED));

        TrackingRecord delivered = register(
                register(start(), MilestoneKind.PICKUP, "JPTYO", "2026-10-31T00:00:00Z"),
                MilestoneKind.DELIVERY,
                "USLAX",
                "2026-11-16T00:00:00Z");
        assertThat(delivered.reassignSchedule("RC-2026-0001", 1, redesigned()))
                .isEqualTo(new ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal.TRACKING_COMPLETED));
    }

    @Test
    void 結べなくなる実績は残り予定に結ばれない() {
        // KRPUS の積替は旧予定で結べる。新しい経路版が釜山を通らなければ、実績は残り予定に結ばない
        TrackingRecord transshipped = register(
                register(start(), MilestoneKind.DEPARTURE, "JPTYO", "2026-11-01T01:00:00Z"),
                MilestoneKind.TRANSSHIPMENT,
                "KRPUS",
                "2026-11-03T01:00:00Z");
        Schedule viaShanghai = new Schedule(
                "RC-2026-0001",
                2,
                List.of(
                        leg("V100", "JPTYO", "KRPUS", "2026-11-01T00:00:00Z", "2026-11-03T00:00:00Z"),
                        leg("V400", "KRPUS", "CNSHA", "2026-11-04T00:00:00Z", "2026-11-06T00:00:00Z"),
                        leg("V500", "CNSHA", "USLAX", "2026-11-07T00:00:00Z", "2026-11-22T00:00:00Z")));

        TrackingRecord changed = ((ScheduleReassignmentChange.Changed)
                        transshipped.reassignSchedule("RC-2026-0001", 1, viaShanghai))
                .trackingRecord();

        assertThat(changed.milestones()).isEqualTo(transshipped.milestones());
        assertThat(changed.originalEta()).isEqualTo(at("2026-11-22T00:00:00Z"));
    }

    private static TrackingRecord start() {
        return TrackingRecord.start(TRACKING_NUMBER, BOOKING_ID, SHIPPER, CONSIGNEE, schedule(), STARTED_AT)
                .trackingRecord();
    }

    private static TrackingRecord register(TrackingRecord current, MilestoneKind kind, String location, String at) {
        return current.registerMilestone(
                        kind,
                        new Location(location),
                        at(at),
                        new Source(SourceKind.FIELD_RECORD, "F-" + kind + location, at(at)),
                        REGISTRANT,
                        at("2026-11-17T00:00:00Z"))
                .trackingRecord();
    }
}
