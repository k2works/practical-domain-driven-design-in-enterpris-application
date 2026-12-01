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
import com.example.cargotracker.tracking.application.internal.commands.RegisterCorrectionCommand;
import com.example.cargotracker.tracking.application.internal.commands.RegisterMilestoneCommand;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordScope;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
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

/** 実績の訂正の登録と確かめの入力ポート（US-13 AC2・AC3。Bolt 73）。 */
class TrackingRecordCorrectionCommandTest {

    private static final UserId OPERATOR = new UserId(UUID.fromString("00000000-0000-0000-0000-000000073002"));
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
            repository, Clock.fixed(NOW, ZoneOffset.UTC), new TrackingRecordScope(repository), published::add);

    @BeforeEach
    void 集荷の実績を登録した追跡記録がある() {
        repository.save(TrackingRecord.start(TRACKING_NUMBER, BOOKING_ID, SHIPPER, CONSIGNEE, schedule(), STARTED_AT)
                .trackingRecord());
        service.registerMilestone(
                new RegisterMilestoneCommand(
                        TRACKING_NUMBER,
                        0,
                        MilestoneKind.PICKUP,
                        new Location("JPTYO"),
                        at("2026-11-01T02:30:00Z"),
                        new Source(SourceKind.FIELD_RECORD, "F-118", new UtcInstant(NOW)),
                        OPERATOR),
                MANAGER);
        // 準備の集荷の実績が出した DE-09 は、訂正の登録の発行と分ける
        published.clear();
    }

    @Test
    void 登録すると訂正を保存して版を1増やしイベントは発行しない() {
        assertThat(service.registerCorrection(command(1, "時刻の誤り"), MANAGER))
                .isEqualTo(new CorrectionRegistrationOutcome.Registered(1, 1));

        TrackingRecord saved = saved();
        assertThat(saved.corrections()).singleElement().satisfies(correction -> {
            assertThat(correction.registeredBy()).isEqualTo(OPERATOR);
            assertThat(correction.registeredAt()).isEqualTo(new UtcInstant(NOW));
        });
        assertThat(saved.aggregateVersion()).isEqualTo(2);
        assertThat(published).isEmpty();
    }

    @Test
    void 画面を開いた版が古ければ何も書かずに競合を返す() {
        assertThat(service.registerCorrection(command(0, "時刻の誤り"), MANAGER))
                .isEqualTo(new CorrectionRegistrationOutcome.Conflict());

        assertThat(saved().corrections()).isEmpty();
    }

    @Test
    void 同じ画面からの二重送信は競合になり訂正は1件のまま() {
        service.registerCorrection(command(1, "時刻の誤り"), MANAGER);

        assertThat(service.registerCorrection(command(1, "時刻の誤り"), MANAGER))
                .isEqualTo(new CorrectionRegistrationOutcome.Conflict());
        assertThat(saved().corrections()).hasSize(1);
    }

    @Test
    void 集約が受け付けない訂正は理由を返して保存しない() {
        assertThat(service.registerCorrection(command(1, ""), MANAGER))
                .isEqualTo(new CorrectionRegistrationOutcome.Rejected(CorrectionRejectionReason.REASON_REQUIRED));

        assertThat(saved().aggregateVersion()).isEqualTo(1);
    }

    @Test
    void 担当企業の外の追跡管理者には範囲外を返し版を示さない() {
        assertThat(service.registerCorrection(command(0, "時刻の誤り"), OUTSIDER))
                .isEqualTo(new CorrectionRegistrationOutcome.OutOfScope());
        assertThat(saved().corrections()).isEmpty();
    }

    @Test
    void 追跡管理者でなければ受け付けない() {
        assertThat(service.registerCorrection(command(1, "時刻の誤り"), SUPPORT))
                .isEqualTo(new CorrectionRegistrationOutcome.NotPermitted());
        assertThat(saved().corrections()).isEmpty();
    }

    @Test
    void ない追跡番号は見つからないを返す() {
        assertThat(service.registerCorrection(
                        new RegisterCorrectionCommand(new TrackingNumber("CTZZZZZZZZ9999"), 1, 1, corrected(), "時刻の誤り"),
                        MANAGER))
                .isEqualTo(new CorrectionRegistrationOutcome.NotFound());
    }

    @Test
    void 確かめは受け付けられる訂正でも何も書かない() {
        assertThat(service.checkCorrection(command(1, "時刻の誤り"), MANAGER))
                .isEqualTo(new CorrectionRegistrationOutcome.Acceptable());

        assertThat(saved().corrections()).isEmpty();
        assertThat(saved().aggregateVersion()).isEqualTo(1);
    }

    @Test
    void 確かめは登録と同じ理由と競合と権限の結果を返す() {
        assertThat(service.checkCorrection(command(1, ""), MANAGER))
                .isEqualTo(new CorrectionRegistrationOutcome.Rejected(CorrectionRejectionReason.REASON_REQUIRED));
        assertThat(service.checkCorrection(command(0, "時刻の誤り"), MANAGER))
                .isEqualTo(new CorrectionRegistrationOutcome.Conflict());
        assertThat(service.checkCorrection(command(1, "時刻の誤り"), OUTSIDER))
                .isEqualTo(new CorrectionRegistrationOutcome.OutOfScope());
        assertThat(service.checkCorrection(command(1, "時刻の誤り"), SUPPORT))
                .isEqualTo(new CorrectionRegistrationOutcome.NotPermitted());
    }

    private TrackingRecord saved() {
        return repository.findByTrackingNumber(TRACKING_NUMBER).orElseThrow();
    }

    private static CorrectedMilestoneValue corrected() {
        return new CorrectedMilestoneValue(MilestoneKind.PICKUP, new Location("JPTYO"), at("2026-11-01T02:00:00Z"));
    }

    private static RegisterCorrectionCommand command(long expectedVersion, String reason) {
        return new RegisterCorrectionCommand(TRACKING_NUMBER, expectedVersion, 1, corrected(), reason);
    }
}
