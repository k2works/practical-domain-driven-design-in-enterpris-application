package com.example.cargotracker.tracking.application.internal.commandservices;

import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.BusinessOperationRecorder;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.application.internal.commands.RegisterCorrectionCommand;
import com.example.cargotracker.tracking.application.internal.commands.RegisterMilestoneCommand;
import com.example.cargotracker.tracking.application.internal.commands.ReviseDraftCommand;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordLookup;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordScope;
import com.example.cargotracker.tracking.domain.events.TrackingPlacedUnderReview;
import com.example.cargotracker.tracking.domain.model.aggregates.ConcurrentTrackingRecordUpdateException;
import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionApproval;
import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionDismissalResult;
import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionRegistration;
import com.example.cargotracker.tracking.domain.model.aggregates.DraftRevisionResult;
import com.example.cargotracker.tracking.domain.model.aggregates.MilestoneAdoption;
import com.example.cargotracker.tracking.domain.model.aggregates.MilestoneRegistration;
import com.example.cargotracker.tracking.domain.model.aggregates.MilestoneRegistrationRejected;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.AdoptionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.time.Clock;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 追跡記録の入力ポート（追跡管理者が使う。US-12）。トランザクションの境界になる。登録時刻は Clock から得る。
 * 登録・採用で追跡記録が確認中に入ったときだけ、保存の後に同じトランザクションで DE-18（{@link TrackingPlacedUnderReview}）を発行する（Bolt 39gc。前例は
 * DE-22 の TrackingStartEventHandler）。状態が採用になった集荷・引渡しでは、同じく保存の後に DE-09・DE-10 を発行する（Bolt 39g2。追跡の listener が
 * 予約の公開 API で予約の状態と輸送段階を進める）。保存が競合したら発行しない。
 * 読み出しの直後に担当範囲を判定し（{@link TrackingRecordScope}。Bolt 38g。US-16 AC4）、範囲の外なら何も書かずに範囲外の結果を返す。判定は
 * 発生時刻の判定・登録済みの判定・版の照合より先（範囲の外の追跡記録の実績や版を示さない）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code TrackingConfiguration} が担う。
 */
@Service
public class TrackingRecordCommandService {

    private final TrackingRecordRepository repository;
    private final Clock clock;
    private final TrackingRecordScope scope;
    private final ApplicationEventPublisher eventPublisher;
    private final BusinessOperationRecorder recorder;

    public TrackingRecordCommandService(
            TrackingRecordRepository repository,
            Clock clock,
            TrackingRecordScope scope,
            ApplicationEventPublisher eventPublisher,
            BusinessOperationRecorder recorder) {
        this.repository = repository;
        this.clock = clock;
        this.scope = scope;
        this.eventPublisher = eventPublisher;
        this.recorder = recorder;
    }

    /**
     * 出典と発生時刻を指定して主要実績を登録する（US-12 AC1・AC2）。同じ出典の実績が登録済みかを版の照合より先に確かめ、
     * 二重送信（画面を開いたときの版のまま）にも既存の実績を返す（T-INV-02）。
     */
    @Transactional
    public MilestoneRegistrationOutcome registerMilestone(
            RegisterMilestoneCommand command, AuthenticatedActor operator) {
        TrackingRecord trackingRecord;
        switch (scope.find(command.trackingNumber(), operator)) {
            case TrackingRecordLookup.Found(TrackingRecord found) -> trackingRecord = found;
            case TrackingRecordLookup.NotFound _ -> {
                return new MilestoneRegistrationOutcome.NotFound();
            }
            case TrackingRecordLookup.OutOfScope _ -> {
                return new MilestoneRegistrationOutcome.OutOfScope();
            }
        }
        MilestoneRegistration registration;
        try {
            registration = trackingRecord.registerMilestone(
                    command.kind(),
                    command.location(),
                    command.occurredAt(),
                    command.source(),
                    command.registrant(),
                    new UtcInstant(clock.instant()));
        } catch (MilestoneRegistrationRejected rejected) {
            return new MilestoneRegistrationOutcome.Rejected(rejected.reason());
        }
        if (registration.alreadyRegistered()) {
            return new MilestoneRegistrationOutcome.AlreadyRegistered(
                    registration.milestone().milestoneNo());
        }
        if (trackingRecord.aggregateVersion() != command.expectedVersion()) {
            return new MilestoneRegistrationOutcome.Conflict();
        }
        try {
            repository.update(registration.trackingRecord());
        } catch (ConcurrentTrackingRecordUpdateException _) {
            return new MilestoneRegistrationOutcome.Conflict();
        }
        registration.placedUnderReview().ifPresent(eventPublisher::publishEvent);
        registration.pickupAdopted().ifPresent(eventPublisher::publishEvent);
        registration.deliveryConfirmed().ifPresent(eventPublisher::publishEvent);
        record(
                BusinessOperation.MILESTONE_REGISTERED,
                operator,
                command.trackingNumber(),
                registration.milestone().milestoneNo(),
                null,
                registration.milestone().state().name());
        return new MilestoneRegistrationOutcome.Registered(
                registration.milestone().milestoneNo(),
                registration.milestone().state(),
                registration.trackingRecord().currentStatus());
    }

    /**
     * 追跡管理者が下書きの候補を採用する（US-12 AC1・AC2 の外部の分。Bolt 39gb）。担当範囲を確かめた後、追跡番号の行を押さえて読み直し（DE-13 の受け取りと直列にする。
     * 決定 (5a)）、画面を開いたときの版と比べる。採用の後に新しい DE-13 が届いていれば、版の不一致で競合にする（候補が変わったかもしれないので読み直してもらう）。
     *
     * @param trackingNumber 追跡番号
     * @param milestoneNo 採用する実績の実績番号
     * @param expectedVersion 画面を開いたときの追跡記録の版
     * @param operator 操作者（採用者）
     * @return 採用の結果
     */
    @Transactional
    public MilestoneAdoptionOutcome adoptCandidate(
            TrackingNumber trackingNumber, int milestoneNo, long expectedVersion, AuthenticatedActor operator) {
        return switch (lock(trackingNumber, expectedVersion, operator)) {
            case Locked.NotFound _ -> new MilestoneAdoptionOutcome.NotFound();
            case Locked.OutOfScope _ -> new MilestoneAdoptionOutcome.OutOfScope();
            case Locked.Stale _ -> new MilestoneAdoptionOutcome.Conflict();
            case Locked.Ready(TrackingRecord trackingRecord) -> adopt(trackingRecord, milestoneNo, operator);
        };
    }

    /**
     * 追跡管理者が理由を付けて主要実績の訂正を登録する（US-13 AC1〜AC3。Bolt 73）。承認待ちの記録を足すだけで、イベントは発行しない。
     * 判定の順は、役割 → 担当範囲 → 画面を開いた版 → 集約の判定（版が違えば、集約の理由でなく競合を返す）。
     *
     * @param command 訂正の内容
     * @param operator 操作者（登録者）
     * @return 登録の結果
     */
    @Transactional
    public CorrectionRegistrationOutcome registerCorrection(
            RegisterCorrectionCommand command, AuthenticatedActor operator) {
        return switch (judgeCorrection(command, operator)) {
            case CorrectionJudgement.Stopped(CorrectionRegistrationOutcome stopped) -> stopped;
            case CorrectionJudgement.Accepted(CorrectionRegistration.Registered registered) ->
                save(registered, operator);
        };
    }

    /**
     * 訂正を登録できるかを確かめる（確認の画面。Bolt 73）。登録と同じ判定で、何も書かない。
     *
     * @param command 訂正の内容
     * @param operator 操作者
     * @return 確かめた結果（登録できるなら {@link CorrectionRegistrationOutcome.Acceptable}）
     */
    @Transactional(readOnly = true)
    public CorrectionRegistrationOutcome checkCorrection(
            RegisterCorrectionCommand command, AuthenticatedActor operator) {
        return switch (judgeCorrection(command, operator)) {
            case CorrectionJudgement.Stopped(CorrectionRegistrationOutcome stopped) -> stopped;
            case CorrectionJudgement.Accepted _ -> new CorrectionRegistrationOutcome.Acceptable();
        };
    }

    /**
     * 追跡管理者が承認待ちの訂正を承認して反映する（US-13 AC1・AC5。Bolt 74）。下書きの採用と同じく、担当範囲を確かめた後に追跡記録の行を押さえて
     * 読み直し、画面を開いた版と比べる。反映で確認中に入る・採用の集荷や引渡しができるときは、保存の後に同じトランザクションで発行する。
     *
     * @param trackingNumber 追跡番号
     * @param correctionNo 訂正番号
     * @param expectedVersion 画面を開いたときの追跡記録の版
     * @param operator 操作者（承認者）
     * @return 承認の結果
     */
    @Transactional
    public CorrectionApprovalOutcome approveCorrection(
            TrackingNumber trackingNumber, int correctionNo, long expectedVersion, AuthenticatedActor operator) {
        if (!operator.hasRole(Role.TRACKING_MANAGER)) {
            return new CorrectionApprovalOutcome.NotPermitted();
        }
        return switch (lock(trackingNumber, expectedVersion, operator)) {
            case Locked.NotFound _ -> new CorrectionApprovalOutcome.NotFound();
            case Locked.OutOfScope _ -> new CorrectionApprovalOutcome.OutOfScope();
            case Locked.Stale _ -> new CorrectionApprovalOutcome.Conflict();
            case Locked.Ready(TrackingRecord trackingRecord) -> approve(trackingRecord, correctionNo, operator);
        };
    }

    private CorrectionApprovalOutcome approve(
            TrackingRecord trackingRecord, int correctionNo, AuthenticatedActor operator) {
        return switch (trackingRecord.approveCorrection(correctionNo, operator.userId(), now())) {
            case CorrectionApproval.Approved approved -> save(approved, operator);
            case CorrectionApproval.Rejected(var reason) -> new CorrectionApprovalOutcome.Rejected(reason);
        };
    }

    private CorrectionApprovalOutcome save(CorrectionApproval.Approved approved, AuthenticatedActor operator) {
        try {
            repository.update(approved.trackingRecord());
        } catch (ConcurrentTrackingRecordUpdateException _) {
            return new CorrectionApprovalOutcome.Conflict();
        }
        approved.placedUnderReview().ifPresent(eventPublisher::publishEvent);
        approved.pickupAdopted().ifPresent(eventPublisher::publishEvent);
        approved.deliveryConfirmed().ifPresent(eventPublisher::publishEvent);
        record(
                BusinessOperation.CORRECTION_APPROVED,
                operator,
                approved.trackingRecord().trackingNumber(),
                approved.correction().correctionNo(),
                CorrectionStatus.PENDING_APPROVAL.name(),
                approved.correction().status().name());
        return new CorrectionApprovalOutcome.Approved(
                approved.correction().correctionNo(),
                approved.correction().milestoneNo(),
                approved.trackingRecord().currentStatus());
    }

    /**
     * 追跡管理者が承認待ちの訂正を理由を付けて却下する（Bolt 74-1。台帳 D-181。仮）。承認と同じく、担当範囲を確かめた後に追跡記録の行を押さえて
     * 読み直し、画面を開いた版と比べる。値は変えないので、イベントは発行しない。
     *
     * @param trackingNumber 追跡番号
     * @param correctionNo 訂正番号
     * @param expectedVersion 画面を開いたときの追跡記録の版
     * @param reason 却下の理由
     * @param operator 操作者
     * @return 却下の結果
     */
    @Transactional
    public CorrectionDismissalOutcome dismissCorrection(
            TrackingNumber trackingNumber,
            int correctionNo,
            long expectedVersion,
            String reason,
            AuthenticatedActor operator) {
        if (!operator.hasRole(Role.TRACKING_MANAGER)) {
            return new CorrectionDismissalOutcome.NotPermitted();
        }
        return switch (lock(trackingNumber, expectedVersion, operator)) {
            case Locked.NotFound _ -> new CorrectionDismissalOutcome.NotFound();
            case Locked.OutOfScope _ -> new CorrectionDismissalOutcome.OutOfScope();
            case Locked.Stale _ -> new CorrectionDismissalOutcome.Conflict();
            case Locked.Ready(TrackingRecord trackingRecord) -> dismiss(trackingRecord, correctionNo, reason, operator);
        };
    }

    private CorrectionDismissalOutcome dismiss(
            TrackingRecord trackingRecord, int correctionNo, String reason, AuthenticatedActor operator) {
        return switch (trackingRecord.dismissCorrection(correctionNo, operator.userId(), reason, now())) {
            case CorrectionDismissalResult.Dismissed dismissed -> save(dismissed, operator);
            case CorrectionDismissalResult.Refused(var refusal) -> new CorrectionDismissalOutcome.Refused(refusal);
        };
    }

    private CorrectionDismissalOutcome save(
            CorrectionDismissalResult.Dismissed dismissed, AuthenticatedActor operator) {
        try {
            repository.update(dismissed.trackingRecord());
        } catch (ConcurrentTrackingRecordUpdateException _) {
            return new CorrectionDismissalOutcome.Conflict();
        }
        record(
                BusinessOperation.CORRECTION_DISMISSED,
                operator,
                dismissed.trackingRecord().trackingNumber(),
                dismissed.correction().correctionNo(),
                CorrectionStatus.PENDING_APPROVAL.name(),
                dismissed.correction().status().name());
        return new CorrectionDismissalOutcome.Dismissed(
                dismissed.correction().correctionNo(), dismissed.correction().milestoneNo());
    }

    /**
     * 追跡管理者が採用の前の下書き実績を直す（US-13 AC4、T-INV-07。Bolt 75）。二者確認は要らない。下書きの採用と同じく、行を押さえて読み直し、
     * 画面を開いた版と比べる。状態と現在状態は変えないので、イベントは発行しない。
     *
     * @param command 修正の内容
     * @param operator 操作者（直す人）
     * @return 修正の結果
     */
    @Transactional
    public DraftRevisionOutcome reviseDraft(ReviseDraftCommand command, AuthenticatedActor operator) {
        if (!operator.hasRole(Role.TRACKING_MANAGER)) {
            return new DraftRevisionOutcome.NotPermitted();
        }
        return switch (lock(command.trackingNumber(), command.expectedVersion(), operator)) {
            case Locked.NotFound _ -> new DraftRevisionOutcome.NotFound();
            case Locked.OutOfScope _ -> new DraftRevisionOutcome.OutOfScope();
            case Locked.Stale _ -> new DraftRevisionOutcome.Conflict();
            case Locked.Ready(TrackingRecord trackingRecord) -> revise(trackingRecord, command, operator);
        };
    }

    private DraftRevisionOutcome revise(
            TrackingRecord trackingRecord, ReviseDraftCommand command, AuthenticatedActor operator) {
        return switch (trackingRecord.reviseDraft(command.milestoneNo(), command.value(), operator.userId(), now())) {
            case DraftRevisionResult.Revised revised -> save(revised);
            case DraftRevisionResult.Refused(var reason) -> new DraftRevisionOutcome.Refused(reason);
        };
    }

    private DraftRevisionOutcome save(DraftRevisionResult.Revised revised) {
        try {
            repository.update(revised.trackingRecord());
        } catch (ConcurrentTrackingRecordUpdateException _) {
            return new DraftRevisionOutcome.Conflict();
        }
        return new DraftRevisionOutcome.Revised(revised.revision().milestoneNo());
    }

    private CorrectionJudgement judgeCorrection(RegisterCorrectionCommand command, AuthenticatedActor operator) {
        if (!operator.hasRole(Role.TRACKING_MANAGER)) {
            return stopped(new CorrectionRegistrationOutcome.NotPermitted());
        }
        TrackingRecord trackingRecord;
        switch (scope.find(command.trackingNumber(), operator)) {
            case TrackingRecordLookup.Found(TrackingRecord found) -> trackingRecord = found;
            case TrackingRecordLookup.NotFound _ -> {
                return stopped(new CorrectionRegistrationOutcome.NotFound());
            }
            case TrackingRecordLookup.OutOfScope _ -> {
                return stopped(new CorrectionRegistrationOutcome.OutOfScope());
            }
        }
        if (trackingRecord.aggregateVersion() != command.expectedVersion()) {
            return stopped(new CorrectionRegistrationOutcome.Conflict());
        }
        return switch (trackingRecord.registerCorrection(
                command.milestoneNo(),
                command.value(),
                command.reason(),
                operator.userId(),
                new UtcInstant(clock.instant()))) {
            case CorrectionRegistration.Registered registered -> new CorrectionJudgement.Accepted(registered);
            case CorrectionRegistration.Rejected(var reason) ->
                stopped(new CorrectionRegistrationOutcome.Rejected(reason));
        };
    }

    private static CorrectionJudgement stopped(CorrectionRegistrationOutcome outcome) {
        return new CorrectionJudgement.Stopped(outcome);
    }

    private CorrectionRegistrationOutcome save(
            CorrectionRegistration.Registered registered, AuthenticatedActor operator) {
        try {
            repository.update(registered.trackingRecord());
        } catch (ConcurrentTrackingRecordUpdateException _) {
            return new CorrectionRegistrationOutcome.Conflict();
        }
        record(
                BusinessOperation.CORRECTION_REGISTERED,
                operator,
                registered.trackingRecord().trackingNumber(),
                registered.correction().correctionNo(),
                null,
                registered.correction().status().name());
        return new CorrectionRegistrationOutcome.Registered(
                registered.correction().correctionNo(), registered.correction().milestoneNo());
    }

    /** 訂正の判定（保存する前）。 */
    private sealed interface CorrectionJudgement {

        record Stopped(CorrectionRegistrationOutcome outcome) implements CorrectionJudgement {}

        record Accepted(CorrectionRegistration.Registered registration) implements CorrectionJudgement {}
    }

    private MilestoneAdoptionOutcome adopt(
            TrackingRecord trackingRecord, int milestoneNo, AuthenticatedActor operator) {
        return switch (trackingRecord.adoptCandidate(milestoneNo, operator.userId(), now())) {
            case MilestoneAdoption.Adopted adopted -> save(adopted, operator);
            case MilestoneAdoption.SameAsAdopted(Milestone decided) ->
                decided.state() == MilestoneState.UNDER_REVIEW
                        ? new MilestoneAdoptionOutcome.SameAsUnderReview(decided.milestoneNo())
                        : new MilestoneAdoptionOutcome.SameAsAdopted(decided.milestoneNo());
            case MilestoneAdoption.Rejected(AdoptionRejectionReason reason, Optional<Milestone> decided) ->
                new MilestoneAdoptionOutcome.Rejected(reason, decided.map(Milestone::state));
        };
    }

    /**
     * 状態を変える操作の前の共通の手順。担当範囲を確かめてから追跡記録の行を押さえて読み直し（DE-13 の受け取りと直列にする。Bolt 39gb の決定 (5a)）、
     * 画面を開いた版と比べる。
     */
    private Locked lock(TrackingNumber trackingNumber, long expectedVersion, AuthenticatedActor operator) {
        switch (scope.find(trackingNumber, operator)) {
            case TrackingRecordLookup.Found _ -> {
                // 範囲の中。ロックして読み直す
            }
            case TrackingRecordLookup.NotFound _ -> {
                return new Locked.NotFound();
            }
            case TrackingRecordLookup.OutOfScope _ -> {
                return new Locked.OutOfScope();
            }
        }
        TrackingRecord trackingRecord =
                repository.findByTrackingNumberForUpdate(trackingNumber).orElse(null);
        if (trackingRecord == null) {
            return new Locked.NotFound();
        }
        return trackingRecord.aggregateVersion() == expectedVersion
                ? new Locked.Ready(trackingRecord)
                : new Locked.Stale();
    }

    /** 保存できた操作だけを残す。訂正の値と理由は写さない（ADR-028）。 */
    private void record(
            BusinessOperation operation,
            AuthenticatedActor operator,
            TrackingNumber trackingNumber,
            int number,
            String before,
            String after) {
        recorder.record(
                new BusinessOperationEntry(operation, operator, trackingNumber.value(), number, before, after, now()));
    }

    private UtcInstant now() {
        return new UtcInstant(clock.instant());
    }

    /** 行を押さえて読み直した結果。 */
    private sealed interface Locked {

        record Ready(TrackingRecord trackingRecord) implements Locked {}

        record NotFound() implements Locked {}

        record OutOfScope() implements Locked {}

        record Stale() implements Locked {}
    }

    private MilestoneAdoptionOutcome save(MilestoneAdoption.Adopted adopted, AuthenticatedActor operator) {
        try {
            repository.update(adopted.trackingRecord());
        } catch (ConcurrentTrackingRecordUpdateException _) {
            return new MilestoneAdoptionOutcome.Conflict();
        }
        adopted.placedUnderReview().ifPresent(eventPublisher::publishEvent);
        adopted.pickupAdopted().ifPresent(eventPublisher::publishEvent);
        adopted.deliveryConfirmed().ifPresent(eventPublisher::publishEvent);
        // 採用できるのは下書きだけ
        record(
                BusinessOperation.MILESTONE_ADOPTED,
                operator,
                adopted.trackingRecord().trackingNumber(),
                adopted.milestone().milestoneNo(),
                MilestoneState.DRAFT.name(),
                adopted.milestone().state().name());
        return new MilestoneAdoptionOutcome.Adopted(
                adopted.milestone().milestoneNo(),
                adopted.milestone().state(),
                adopted.trackingRecord().currentStatus());
    }
}
