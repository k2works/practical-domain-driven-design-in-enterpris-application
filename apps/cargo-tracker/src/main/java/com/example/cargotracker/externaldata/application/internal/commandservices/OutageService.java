package com.example.cargotracker.externaldata.application.internal.commandservices;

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
import com.example.cargotracker.externaldata.domain.model.aggregates.DataSourceRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.DuplicateOpenOutageException;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntry;
import com.example.cargotracker.externaldata.domain.model.aggregates.ManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.Outage;
import com.example.cargotracker.externaldata.domain.model.aggregates.OutageRepository;
import com.example.cargotracker.externaldata.domain.model.rules.ManualEntryRule;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryRefusal;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 連携停止の記録と手動情報の登録のサービス（Bolt 77、US-15 AC1、BR-08、CP-77-2・CP-77-3）。データ責任者が、情報源ごとに停止の開始と復旧を記録し、
 * 続いている停止に出典を示して手動情報を登録する。開始の時刻は過去も入れられ、未来は断る。復旧の時刻は開始より後で、未来は断る。手動情報は、
 * 続いている停止にだけ登録でき、追跡や経路の値は変えない。外部データはトランザクションスクリプト（ADR-002）で、1 つのトランザクションの中で
 * 役割 → 対象 → 定めの順に確かめる。復旧と登録は停止の行を読み取って待たせ、重ならないようにする。時刻は Clock から 1 回取り、マイクロ秒に切り捨てる。
 */
@Service // JIG がユースケースとして読む印（組み立ては ExternalDataConfiguration）
public class OutageService {

    private final OutageRepository outages;
    private final ManualEntryRepository entries;
    private final DataSourceRepository dataSources;
    private final Clock clock;

    public OutageService(
            OutageRepository outages, ManualEntryRepository entries, DataSourceRepository dataSources, Clock clock) {
        this.outages = outages;
        this.entries = entries;
        this.dataSources = dataSources;
        this.clock = clock;
    }

    /**
     * 停止の開始を記録する。
     *
     * @param actor 操作者（データ責任者）
     * @param command 開始のコマンド
     */
    @Transactional
    public OutageOutcome start(AuthenticatedActor actor, StartOutageCommand command) {
        if (!permitted(actor)) {
            return new NotPermitted();
        }
        Optional<DataSource> source = dataSources.findById(command.dataSourceId());
        if (source.isEmpty()) {
            return new Refused(Refusal.NOT_FOUND);
        }
        if (source.get().approvalStatus() == ApprovalStatus.CANDIDATE) {
            return new Refused(Refusal.SOURCE_NOT_ELIGIBLE);
        }
        Instant startedAt = micros(command.startedAt());
        if (startedAt.isAfter(now())) {
            return new Refused(Refusal.START_IN_FUTURE);
        }
        if (outages.findOpenByDataSource(source.get().id()).isPresent()) {
            return new Refused(Refusal.ALREADY_OPEN);
        }
        Outage outage = Outage.start(
                UUID.randomUUID(), source.get().id(), startedAt, actor.userId().value());
        try {
            outages.add(outage);
        } catch (DuplicateOpenOutageException e) {
            return new Refused(Refusal.ALREADY_OPEN);
        }
        return new Done(outage.id());
    }

    /**
     * 停止の復旧を記録する。
     *
     * @param actor 操作者（データ責任者）
     * @param command 復旧のコマンド
     */
    @Transactional
    public OutageOutcome end(AuthenticatedActor actor, EndOutageCommand command) {
        if (!permitted(actor)) {
            return new NotPermitted();
        }
        Optional<Outage> found = outages.findByIdForUpdate(command.outageId());
        if (found.isEmpty()) {
            return new Refused(Refusal.NOT_FOUND);
        }
        Outage outage = found.get();
        if (!outage.open()) {
            return new Refused(Refusal.ALREADY_ENDED);
        }
        Instant endedAt = micros(command.endedAt());
        if (!endedAt.isAfter(outage.startedAt())) {
            return new Refused(Refusal.END_NOT_AFTER_START);
        }
        if (endedAt.isAfter(now())) {
            return new Refused(Refusal.END_IN_FUTURE);
        }
        if (!outages.end(outage.end(actor.userId().value(), endedAt))) {
            return new Refused(Refusal.ALREADY_ENDED);
        }
        return new Done(outage.id());
    }

    /**
     * 続いている停止に手動情報を登録する。入力者・入力時刻・仮の状態を残す。
     *
     * @param actor 操作者（データ責任者）
     * @param command 登録のコマンド
     */
    @Transactional
    public OutageOutcome registerManualEntry(AuthenticatedActor actor, RegisterManualEntryCommand command) {
        if (!permitted(actor)) {
            return new NotPermitted();
        }
        Optional<Outage> found = outages.findByIdForUpdate(command.outageId());
        if (found.isEmpty()) {
            return new Refused(Refusal.NOT_FOUND);
        }
        if (!found.get().open()) {
            return new Refused(Refusal.OUTAGE_ENDED);
        }
        Optional<ManualEntryRefusal> refusal = ManualEntryRule.refusalOf(
                command.targetType(), command.targetKey(), command.valueSummary(), command.sourceRef());
        if (refusal.isPresent()) {
            return new EntryRefused(refusal.get());
        }
        ManualEntry entry = ManualEntry.register(
                UUID.randomUUID(),
                found.get(),
                command.sourceRef().strip(),
                actor.userId().value(),
                now(),
                command.targetType(),
                command.targetKey().strip(),
                command.valueSummary().strip());
        entries.add(entry);
        return new Done(entry.id());
    }

    private static boolean permitted(AuthenticatedActor actor) {
        return actor.hasRole(Role.DATA_STEWARD);
    }

    private Instant now() {
        return micros(clock.instant());
    }

    private static Instant micros(Instant instant) {
        return instant.truncatedTo(ChronoUnit.MICROS);
    }
}
