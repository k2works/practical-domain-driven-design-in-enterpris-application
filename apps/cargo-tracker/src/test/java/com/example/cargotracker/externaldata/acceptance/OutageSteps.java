package com.example.cargotracker.externaldata.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.externaldata.application.internal.commands.EndOutageCommand;
import com.example.cargotracker.externaldata.application.internal.commands.RegisterManualEntryCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartOutageCommand;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.Done;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.EntryRefused;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.Refusal;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.Refused;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageService;
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSource;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryDataSourceRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryOutageRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntry;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryRefusal;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 連携停止の記録と手動情報の登録の受入シナリオのステップ（US-15 AC1、BR-08。Bolt 77）。情報源は {@code ExternalRecordIngestionSteps} の前提で入れ、
 * 提供元の名前で引く。
 */
public class OutageSteps {

    /** 受入シナリオのデータ責任者。 */
    private static final UUID STEWARD_ID = UUID.fromString("00000000-0000-0000-0000-000000770101");

    private static final AuthenticatedActor DATA_STEWARD = new AuthenticatedActor(
            new UserId(STEWARD_ID),
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000770102")),
            Set.of(Role.DATA_STEWARD),
            "データ責任者",
            "運営会社");

    private final InMemoryDataSourceRepository dataSources;
    private final InMemoryOutageRepository outages;
    private final InMemoryManualEntryRepository entries;
    private final OutageService service;

    private UUID outageId;
    private OutageOutcome outcome;

    public OutageSteps(
            InMemoryDataSourceRepository dataSources,
            InMemoryOutageRepository outages,
            InMemoryManualEntryRepository entries,
            OutageService service) {
        this.dataSources = dataSources;
        this.outages = outages;
        this.entries = entries;
        this.service = service;
    }

    @前提("データ責任者が提供元 {string} の停止を {string} から記録した")
    public void 停止を記録した(String provider, String startedAt) {
        outcome = service.start(
                DATA_STEWARD, new StartOutageCommand(sourceOf(provider).id(), Instant.parse(startedAt)));
        outageId = ((Done) outcome).id();
    }

    @前提("データ責任者がその停止の復旧を {string} と記録した")
    public void 復旧を記録した(String endedAt) {
        outcome = service.end(DATA_STEWARD, new EndOutageCommand(outageId, Instant.parse(endedAt)));
        assertThat(outcome).isInstanceOf(Done.class);
    }

    @もし("データ責任者が提供元 {string} の停止を {string} から記録しようとする")
    public void 停止の記録を試みる(String provider, String startedAt) {
        outcome = service.start(
                DATA_STEWARD, new StartOutageCommand(sourceOf(provider).id(), Instant.parse(startedAt)));
    }

    @もし("データ責任者がその停止に航海番号 {string}・内容 {string}・出典 {string} の手動情報を登録する")
    public void 手動情報を登録する(String voyageNumber, String value, String sourceRef) {
        outcome = service.registerManualEntry(
                DATA_STEWARD,
                new RegisterManualEntryCommand(outageId, ManualEntryTargetType.VOYAGE, voyageNumber, value, sourceRef));
    }

    @ならば("手動情報は入力者がデータ責任者・入力時刻 {string}・仮の状態で {int} 件残る")
    public void 手動情報が残る(String enteredAt, int count) {
        List<ManualEntry> saved = entries.all();
        assertThat(saved).hasSize(count);
        ManualEntry entry = saved.get(0);
        assertThat(entry.enteredBy()).isEqualTo(STEWARD_ID);
        assertThat(entry.enteredAt()).isEqualTo(Instant.parse(enteredAt));
        assertThat(entry.provisional()).isTrue();
    }

    @ならば("その手動情報の出典は {string} である")
    public void 出典は(String sourceRef) {
        assertThat(entries.all().get(0).sourceRef()).isEqualTo(sourceRef);
    }

    @ならば("登録は出典が空として断られ、手動情報は {int} 件である")
    public void 出典が空で断られる(int count) {
        assertThat(outcome).isEqualTo(new EntryRefused(ManualEntryRefusal.SOURCE_REF_BLANK));
        assertThat(entries.all()).hasSize(count);
    }

    @ならば("登録は停止が終わっているとして断られ、手動情報は {int} 件である")
    public void 停止が終わっていて断られる(int count) {
        assertThat(outcome).isEqualTo(new Refused(Refusal.OUTAGE_ENDED));
        assertThat(entries.all()).hasSize(count);
    }

    @ならば("記録は終わっていない停止があるとして断られ、停止は {int} 件である")
    public void 続いている停止があって断られる(int count) {
        assertThat(outcome).isEqualTo(new Refused(Refusal.ALREADY_OPEN));
        assertThat(outages.findAll()).hasSize(count);
    }

    private DataSource sourceOf(String provider) {
        return dataSources.all().stream()
                .filter(source -> source.provider().equals(provider))
                .findFirst()
                .orElseThrow();
    }
}
