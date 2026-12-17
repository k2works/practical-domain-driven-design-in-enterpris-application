package com.example.cargotracker.externaldata.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.externaldata.application.internal.commands.EndOutageCommand;
import com.example.cargotracker.externaldata.application.internal.commands.RegisterManualEntryCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartOutageCommand;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.Done;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.EntryRefused;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.NotPermitted;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.Refusal;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.Refused;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource.ApprovalStatus;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryDataSourceRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryOutageRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntry;
import com.example.cargotracker.externaldata.domain.model.aggregates.Outage;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryRefusal;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** 連携停止の記録と手動情報の登録のサービス（Bolt 77、US-15 AC1、CP-77-2・CP-77-3）。メモリの実装と固定の Clock で確かめる。 */
class OutageServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T03:00:00.123456Z");
    private static final UUID STEWARD_ID = UUID.fromString("00000000-0000-0000-0000-000000770010");
    private static final UUID SOURCE_ID = UUID.fromString("00000000-0000-0000-0000-000000770011");
    private static final AuthenticatedActor STEWARD = actor(STEWARD_ID, Role.DATA_STEWARD);
    private static final AuthenticatedActor TRACKING_MANAGER =
            actor(UUID.fromString("00000000-0000-0000-0000-000000770012"), Role.TRACKING_MANAGER);

    private final InMemoryDataSourceRepository dataSources = new InMemoryDataSourceRepository();
    private final InMemoryOutageRepository outages = new InMemoryOutageRepository();
    private final InMemoryManualEntryRepository entries = new InMemoryManualEntryRepository();
    private final OutageService service =
            new OutageService(outages, entries, dataSources, Clock.fixed(NOW, ZoneOffset.UTC));

    private static AuthenticatedActor actor(UUID id, Role role) {
        return new AuthenticatedActor(new UserId(id), new CompanyId(UUID.randomUUID()), Set.of(role), "操作者", "運営会社");
    }

    private void source(ApprovalStatus status) {
        dataSources.add(new DataSource(SOURCE_ID, "運送会社A", "MILESTONE", status));
    }

    private UUID startedOutage() {
        source(ApprovalStatus.APPROVED);
        return ((Done) service.start(STEWARD, new StartOutageCommand(SOURCE_ID, NOW.minusSeconds(3600)))).id();
    }

    @ParameterizedTest
    @EnumSource(
            value = ApprovalStatus.class,
            names = {"APPROVED", "SUSPENDED"})
    void 承認済みか停止中の情報源の停止を過去の時刻から記録できる(ApprovalStatus status) {
        source(status);

        OutageOutcome outcome = service.start(STEWARD, new StartOutageCommand(SOURCE_ID, NOW.minusSeconds(3600)));

        Outage saved = outages.findById(((Done) outcome).id()).orElseThrow();
        assertThat(saved.open()).isTrue();
        assertThat(saved.dataSourceId()).isEqualTo(SOURCE_ID);
        assertThat(saved.startedBy()).isEqualTo(STEWARD_ID);
        assertThat(saved.startedAt()).isEqualTo(NOW.minusSeconds(3600));
    }

    @Test
    void 候補の情報源とない情報源の停止は記録しない() {
        source(ApprovalStatus.CANDIDATE);

        assertThat(service.start(STEWARD, new StartOutageCommand(SOURCE_ID, NOW)))
                .isEqualTo(new Refused(Refusal.SOURCE_NOT_ELIGIBLE));
        assertThat(service.start(STEWARD, new StartOutageCommand(UUID.randomUUID(), NOW)))
                .isEqualTo(new Refused(Refusal.NOT_FOUND));
        assertThat(outages.findAll()).isEmpty();
    }

    @Test
    void 開始の時刻が未来なら記録しない() {
        source(ApprovalStatus.APPROVED);

        assertThat(service.start(STEWARD, new StartOutageCommand(SOURCE_ID, NOW.plusSeconds(1))))
                .isEqualTo(new Refused(Refusal.START_IN_FUTURE));
        assertThat(outages.findAll()).isEmpty();
    }

    @Test
    void 同じ情報源の終わっていない停止があれば記録しない() {
        startedOutage();

        assertThat(service.start(STEWARD, new StartOutageCommand(SOURCE_ID, NOW.minusSeconds(60))))
                .isEqualTo(new Refused(Refusal.ALREADY_OPEN));
        assertThat(outages.findAll()).hasSize(1);
    }

    @Test
    void 終わった後なら同じ情報源の停止をもう一度記録できる() {
        UUID id = startedOutage();
        service.end(STEWARD, new EndOutageCommand(id, NOW.minusSeconds(60)));

        assertThat(service.start(STEWARD, new StartOutageCommand(SOURCE_ID, NOW.minusSeconds(30))))
                .isInstanceOf(Done.class);
        assertThat(outages.findAll()).hasSize(2);
    }

    @Test
    void データ責任者でなければ記録しない() {
        source(ApprovalStatus.APPROVED);

        assertThat(service.start(TRACKING_MANAGER, new StartOutageCommand(SOURCE_ID, NOW)))
                .isInstanceOf(NotPermitted.class);
        assertThat(outages.findAll()).isEmpty();
    }

    @Test
    void 復旧の時刻を記録すると停止は終わる() {
        UUID id = startedOutage();

        OutageOutcome outcome = service.end(STEWARD, new EndOutageCommand(id, NOW.minusSeconds(60)));

        assertThat(outcome).isEqualTo(new Done(id));
        Outage saved = outages.findById(id).orElseThrow();
        assertThat(saved.open()).isFalse();
        assertThat(saved.endedBy()).isEqualTo(STEWARD_ID);
        assertThat(saved.endedAt()).isEqualTo(NOW.minusSeconds(60));
    }

    @Test
    void 復旧の時刻は開始より後で未来でなく終わった停止は終わらせない() {
        UUID id = startedOutage();

        assertThat(service.end(STEWARD, new EndOutageCommand(id, NOW.minusSeconds(3600))))
                .isEqualTo(new Refused(Refusal.END_NOT_AFTER_START));
        assertThat(service.end(STEWARD, new EndOutageCommand(id, NOW.plusSeconds(1))))
                .isEqualTo(new Refused(Refusal.END_IN_FUTURE));
        service.end(STEWARD, new EndOutageCommand(id, NOW.minusSeconds(60)));
        assertThat(service.end(STEWARD, new EndOutageCommand(id, NOW.minusSeconds(30))))
                .isEqualTo(new Refused(Refusal.ALREADY_ENDED));
        assertThat(service.end(STEWARD, new EndOutageCommand(UUID.randomUUID(), NOW)))
                .isEqualTo(new Refused(Refusal.NOT_FOUND));
        assertThat(service.end(TRACKING_MANAGER, new EndOutageCommand(id, NOW))).isInstanceOf(NotPermitted.class);
    }

    @Test
    void 停止中に出典を示して手動情報を登録すると入力者と時刻と仮の状態が残る() {
        UUID id = startedOutage();

        OutageOutcome outcome = service.registerManualEntry(
                STEWARD,
                new RegisterManualEntryCommand(
                        id, ManualEntryTargetType.VOYAGE, "V2026-001", "JPTYO を 12/02 に出港", "運送会社A 担当への電話"));

        ManualEntry saved = entries.findById(((Done) outcome).id()).orElseThrow();
        assertThat(saved.outageId()).isEqualTo(id);
        assertThat(saved.dataSourceId()).isEqualTo(SOURCE_ID);
        assertThat(saved.sourceRef()).isEqualTo("運送会社A 担当への電話");
        assertThat(saved.enteredBy()).isEqualTo(STEWARD_ID);
        assertThat(saved.enteredAt()).isEqualTo(Instant.parse("2026-12-02T03:00:00.123456Z"));
        assertThat(saved.provisional()).isTrue();
        assertThat(saved.targetType()).isEqualTo(ManualEntryTargetType.VOYAGE);
        assertThat(saved.targetKey()).isEqualTo("V2026-001");
        assertThat(saved.valueSummary()).isEqualTo("JPTYO を 12/02 に出港");
    }

    @Test
    void 入力の時刻はマイクロ秒に切り捨てる() {
        Instant withNanos = Instant.parse("2026-12-02T03:00:00.123456789Z");
        OutageService nanoService =
                new OutageService(outages, entries, dataSources, Clock.fixed(withNanos, ZoneOffset.UTC));
        source(ApprovalStatus.APPROVED);
        UUID id =
                ((Done) nanoService.start(STEWARD, new StartOutageCommand(SOURCE_ID, withNanos.minusSeconds(60)))).id();

        OutageOutcome outcome = nanoService.registerManualEntry(
                STEWARD, new RegisterManualEntryCommand(id, ManualEntryTargetType.VOYAGE, "V1", "内容", "出典"));

        assertThat(entries.findById(((Done) outcome).id()).orElseThrow().enteredAt())
                .isEqualTo(Instant.parse("2026-12-02T03:00:00.123456Z"));
    }

    @Test
    void 終わった停止にもない停止にも手動情報を登録できない() {
        UUID id = startedOutage();
        service.end(STEWARD, new EndOutageCommand(id, NOW.minusSeconds(60)));
        RegisterManualEntryCommand command =
                new RegisterManualEntryCommand(id, ManualEntryTargetType.VOYAGE, "V1", "内容", "出典");

        assertThat(service.registerManualEntry(STEWARD, command)).isEqualTo(new Refused(Refusal.OUTAGE_ENDED));
        assertThat(service.registerManualEntry(
                        STEWARD,
                        new RegisterManualEntryCommand(
                                UUID.randomUUID(), ManualEntryTargetType.VOYAGE, "V1", "内容", "出典")))
                .isEqualTo(new Refused(Refusal.NOT_FOUND));
        assertThat(entries.findByOutage(id)).isEmpty();
    }

    @Test
    void 出典が空なら登録しない() {
        UUID id = startedOutage();

        assertThat(service.registerManualEntry(
                        STEWARD, new RegisterManualEntryCommand(id, ManualEntryTargetType.VOYAGE, "V1", "内容", " ")))
                .isEqualTo(new EntryRefused(ManualEntryRefusal.SOURCE_REF_BLANK));
        assertThat(entries.findByOutage(id)).isEmpty();
    }

    @Test
    void データ責任者でなければ手動情報を登録しない() {
        UUID id = startedOutage();

        assertThat(service.registerManualEntry(
                        TRACKING_MANAGER,
                        new RegisterManualEntryCommand(id, ManualEntryTargetType.VOYAGE, "V1", "内容", "出典")))
                .isInstanceOf(NotPermitted.class);
        assertThat(entries.findByOutage(id)).isEmpty();
    }
}
