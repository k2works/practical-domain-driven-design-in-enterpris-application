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
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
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
import com.example.cargotracker.tracking.domain.events.PickupMilestoneAdopted;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionApprovalRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissalRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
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

    private final List<BusinessOperationEntry> operations = new ArrayList<>();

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
            repository,
            Clock.fixed(NOW, ZoneOffset.UTC),
            new TrackingRecordScope(repository),
            published::add,
            operations::add);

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
        operations.clear();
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

    private static final AuthenticatedActor ANOTHER = AuthenticatedActorFixture.trackingManagerHandling(
            new UserId(UUID.fromString("00000000-0000-0000-0000-000000074004")), SHIPPER);

    @Test
    void 別の追跡管理者の承認は反映を保存して版を増やす() {
        service.registerCorrection(command(1, "時刻の誤り"), MANAGER);

        assertThat(service.approveCorrection(TRACKING_NUMBER, 1, 2, ANOTHER))
                .isEqualTo(new CorrectionApprovalOutcome.Approved(1, 1, saved().currentStatus()));

        assertThat(saved().corrections().getFirst().status()).isEqualTo(CorrectionStatus.APPLIED);
        assertThat(saved().aggregateVersion()).isEqualTo(3);
        assertThat(published).isEmpty();
    }

    @Test
    void 反映で集荷に直せば保存の後に集荷の採用を発行する() {
        service.registerMilestone(
                new RegisterMilestoneCommand(
                        TRACKING_NUMBER,
                        1,
                        MilestoneKind.RECEIPT_AT_ORIGIN,
                        new Location("JPTYO"),
                        at("2026-11-01T02:40:00Z"),
                        new Source(SourceKind.FIELD_RECORD, "F-119", new UtcInstant(NOW)),
                        OPERATOR),
                MANAGER);
        published.clear();
        service.registerCorrection(
                new RegisterCorrectionCommand(
                        TRACKING_NUMBER,
                        2,
                        2,
                        new CorrectedMilestoneValue(
                                MilestoneKind.PICKUP, new Location("JPTYO"), at("2026-11-01T02:40:00Z")),
                        "種類の誤り"),
                MANAGER);

        service.approveCorrection(TRACKING_NUMBER, 1, 3, ANOTHER);

        assertThat(published).singleElement().isInstanceOf(PickupMilestoneAdopted.class);
    }

    @Test
    void 本人の承認と古い版と担当の外と役割のない承認は何も書かない() {
        service.registerCorrection(command(1, "時刻の誤り"), MANAGER);

        assertThat(service.approveCorrection(TRACKING_NUMBER, 1, 2, MANAGER))
                .isEqualTo(new CorrectionApprovalOutcome.Rejected(CorrectionApprovalRejectionReason.SELF_APPROVAL));
        assertThat(service.approveCorrection(TRACKING_NUMBER, 1, 1, ANOTHER))
                .isEqualTo(new CorrectionApprovalOutcome.Conflict());
        assertThat(service.approveCorrection(TRACKING_NUMBER, 1, 2, OUTSIDER))
                .isEqualTo(new CorrectionApprovalOutcome.OutOfScope());
        assertThat(service.approveCorrection(TRACKING_NUMBER, 1, 2, SUPPORT))
                .isEqualTo(new CorrectionApprovalOutcome.NotPermitted());
        assertThat(service.approveCorrection(new TrackingNumber("CTZZZZZZZZ9999"), 1, 2, ANOTHER))
                .isEqualTo(new CorrectionApprovalOutcome.NotFound());
        assertThat(saved().corrections().getFirst().isPending()).isTrue();
        assertThat(saved().aggregateVersion()).isEqualTo(2);
    }

    @Test
    void 却下は保存して版を1増やしイベントは発行しない() {
        service.registerCorrection(command(1, "時刻の誤り"), MANAGER);

        assertThat(service.dismissCorrection(TRACKING_NUMBER, 1, 2, "元の記録が正しい", ANOTHER))
                .isEqualTo(new CorrectionDismissalOutcome.Dismissed(1, 1));

        assertThat(saved().corrections().getFirst().status()).isEqualTo(CorrectionStatus.REJECTED);
        assertThat(saved().corrections().getFirst().dismissal().dismissedBy()).isEqualTo(ANOTHER.userId());
        assertThat(saved().aggregateVersion()).isEqualTo(3);
        assertThat(published).isEmpty();
    }

    @Test
    void 理由のない却下と古い版と担当の外と役割のない却下は何も書かない() {
        service.registerCorrection(command(1, "時刻の誤り"), MANAGER);

        assertThat(service.dismissCorrection(TRACKING_NUMBER, 1, 2, "", ANOTHER))
                .isEqualTo(new CorrectionDismissalOutcome.Refused(CorrectionDismissalRefusal.REASON_REQUIRED));
        assertThat(service.dismissCorrection(TRACKING_NUMBER, 1, 1, "理由", ANOTHER))
                .isEqualTo(new CorrectionDismissalOutcome.Conflict());
        assertThat(service.dismissCorrection(TRACKING_NUMBER, 1, 2, "理由", OUTSIDER))
                .isEqualTo(new CorrectionDismissalOutcome.OutOfScope());
        assertThat(service.dismissCorrection(TRACKING_NUMBER, 1, 2, "理由", SUPPORT))
                .isEqualTo(new CorrectionDismissalOutcome.NotPermitted());
        assertThat(service.dismissCorrection(new TrackingNumber("CTZZZZZZZZ9999"), 1, 2, "理由", ANOTHER))
                .isEqualTo(new CorrectionDismissalOutcome.NotFound());
        assertThat(saved().corrections().getFirst().isPending()).isTrue();
        assertThat(saved().aggregateVersion()).isEqualTo(2);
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

    @Test
    void 訂正の登録と承認を訂正番号で1件ずつ残す_US17() {
        service.registerCorrection(command(1, "時刻の誤り"), MANAGER);
        service.approveCorrection(TRACKING_NUMBER, 1, 2, ANOTHER);

        assertThat(operations)
                .containsExactly(
                        entry(BusinessOperation.CORRECTION_REGISTERED, MANAGER, null, "PENDING_APPROVAL"),
                        entry(BusinessOperation.CORRECTION_APPROVED, ANOTHER, "PENDING_APPROVAL", "APPLIED"));
    }

    @Test
    void 却下を1件残す_US17() {
        service.registerCorrection(command(1, "時刻の誤り"), MANAGER);
        operations.clear();

        service.dismissCorrection(TRACKING_NUMBER, 1, 2, "元の記録が正しい", ANOTHER);

        assertThat(operations)
                .containsExactly(
                        entry(BusinessOperation.CORRECTION_DISMISSED, ANOTHER, "PENDING_APPROVAL", "REJECTED"));
    }

    @Test
    void 確かめと競合と権限のない訂正は残さない_US17() {
        service.checkCorrection(command(1, "時刻の誤り"), MANAGER);
        service.registerCorrection(command(0, "時刻の誤り"), MANAGER);
        service.registerCorrection(command(1, "時刻の誤り"), SUPPORT);
        service.registerCorrection(command(1, ""), MANAGER);
        service.approveCorrection(TRACKING_NUMBER, 1, 1, ANOTHER);
        service.dismissCorrection(TRACKING_NUMBER, 1, 1, "理由", ANOTHER);

        assertThat(operations).isEmpty();
    }

    @Test
    void 本人の承認と理由のない却下は残さない_US17() {
        service.registerCorrection(command(1, "時刻の誤り"), MANAGER);
        operations.clear();

        service.approveCorrection(TRACKING_NUMBER, 1, 2, MANAGER);
        service.dismissCorrection(TRACKING_NUMBER, 1, 2, "", ANOTHER);

        assertThat(operations).isEmpty();
    }

    private static BusinessOperationEntry entry(
            BusinessOperation operation, AuthenticatedActor operator, String before, String after) {
        return new BusinessOperationEntry(
                operation, operator, TRACKING_NUMBER.value(), 1, before, after, new UtcInstant(NOW));
    }
}
