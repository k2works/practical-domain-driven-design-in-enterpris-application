package com.example.cargotracker.tracking.domain.model.aggregates;

import com.example.cargotracker.shared.annotation.ddd.AggregateRoot;
import com.example.cargotracker.shared.annotation.ddd.CoreConcept;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.domain.events.DeliveryConfirmed;
import com.example.cargotracker.tracking.domain.events.PickupMilestoneAdopted;
import com.example.cargotracker.tracking.domain.events.TrackingPlacedUnderReview;
import com.example.cargotracker.tracking.domain.events.TrackingStarted;
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.rules.CorrectionRegistrationRule;
import com.example.cargotracker.tracking.domain.model.rules.CorrectionStateRule;
import com.example.cargotracker.tracking.domain.model.rules.CurrentStatusDeriver;
import com.example.cargotracker.tracking.domain.model.rules.DraftRevisionRule;
import com.example.cargotracker.tracking.domain.model.rules.LatestEstimateRule;
import com.example.cargotracker.tracking.domain.model.rules.MilestoneSequenceRule;
import com.example.cargotracker.tracking.domain.model.rules.NextExpectedMilestoneRule;
import com.example.cargotracker.tracking.domain.model.rules.VoyageArrivalRule;
import com.example.cargotracker.tracking.domain.model.valueobjects.AdoptionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionApprovalRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissal;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissalRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CustomerMilestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CustomerTrackingView;
import com.example.cargotracker.tracking.domain.model.valueobjects.DerivedStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevision;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevisionRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalMilestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalOrigin;
import com.example.cargotracker.tracking.domain.model.valueobjects.LatestEstimate;
import com.example.cargotracker.tracking.domain.model.valueobjects.LatestEstimateBasis;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneGroup;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneLog;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import com.example.cargotracker.tracking.domain.model.valueobjects.PublicationOrder;
import com.example.cargotracker.tracking.domain.model.valueobjects.Schedule;
import com.example.cargotracker.tracking.domain.model.valueobjects.SchedulePoint;
import com.example.cargotracker.tracking.domain.model.valueobjects.ScheduledLeg;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackedBookingStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.UnderReviewReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.VoyageArrival;
import com.example.cargotracker.tracking.domain.model.valueobjects.VoyagePortCall;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.UUID;

/**
 * 追跡記録。1 つの追跡番号の予定と主要実績、現在状態を持つ（集約ルート。ADR-002・015。Bolt 25・26b）。予約 1 件に 1 件（T-INV-11）。
 * 本予約の確定（DE-07）を受けて、確定した経路版の区間を予定として採用して始める。現在状態は予定を採用した直後の集荷予定で始め（T-INV-08 の
 * 例外）、当初の到着予定と最新の見込みは最後の区間の到着予定で始める（T-INV-10）。
 *
 * <p>主要実績を登録すると、現在状態を採用済みの実績から導出し直す（T-INV-08。{@link CurrentStatusDeriver}）。追跡記録は不変で、登録は
 * 新しい追跡記録を返す。版はリポジトリが保存のときに増やす（楽観ロック）。
 *
 * <p>採用済みの実績と時系列に反する実績（{@link MilestoneSequenceRule}）は確認中で残し、現在状態を確認中にする（T-INV-03。Bolt 39gc）。確認中に入る
 * 登録・採用の結果に DE-18 を載せ、呼び手が保存と同じトランザクションで発行する。
 *
 * <p>状態が採用になった集荷・引渡しの実績では、登録・採用の結果に DE-09・DE-10 を載せる（Bolt 39g2。予約の状態と輸送段階は追跡の listener が予約の
 * 公開 API で進める。ADR-014）。追跡記録の予約状態の写しは完了にしない（【前の決定の変更】(17)。完了後の判定は採用済みの実績から導いた状態で効く）。
 *
 * <p>最新の到着見込みと最終取得時刻は、現在状態と同じく実績が変わったとき（現在状態を導出し直すとき）に採用の実績から導いて持ち、保存した値を読む
 * （Bolt 39g3。{@link LatestEstimateRule}。最終取得時刻は採用の実績の出典の取得時刻のうち最も新しいもの。【業務の判断】(ap)）。当初の到着予定は変えない
 * （T-INV-10）。DE-13 の下書きと完了後の保持のみは採用の実績を変えないので導出し直さない。
 *
 * <p>見込みの根拠（Bolt 39g4c。【業務の判断】(aw)）は見込みと同じ規則の 1 回の評価で決め、見込みと 1 つの値（{@link LatestEstimate}）で持って保存する
 * （読むたびに導かない。正を 1 つにする）。見込みと根拠が合うこと（当初・航海の到着予定・到着の実績は見込みと等しく、出発・積替の実績は当初以上で予定の
 * 時点に結ぶ採用の実績）はコンストラクターで確かめる。Bolt 39g4c の前に見込みを決めた追跡記録は、次に導き直すまで根拠が空。
 *
 * <p>次の予定の実績の予定時刻も同じく、追跡を始めたときと採用の実績が変わったときに導いて持ち、保存した値を読む（Bolt 39g4。{@link NextExpectedMilestoneRule}。
 * 【業務の判断】(aq)）。完了後（予約状態が完了か、採用済みの実績から導いた状態が引渡し済み）は空にする。鮮度超過は持たず、読むときに照会サービスが
 * 鮮度の判定で決める（【業務の判断】(ar)）。
 *
 * <p>最後の区間の航海の採用値（DE-12）を受けると、自分の予定で航海の到着予定を結び（{@link VoyageArrivalRule}。【業務の判断】(au)）、保存した公開の順より
 * 厳密に新しい知らせだけを受ける（Bolt 39g4b）。受けたときは最新の到着見込み（実績の遅れの見込みとの遅い方。(at)、D-136）と最終取得時刻（受けた知らせの
 * 取得時刻を含める。(av)）と見込みの根拠（Bolt 39g4c）だけを導き直し、現在状態と次の予定の実績は保存した値のまま持つ。実績が変わって導出し直すときも、保存した航海の到着予定を使う。
 * 完了後・取消済み・最後の区間でない航海の知らせは受けない。
 *
 * <p>訂正（Bolt 73。US-13）は原実績を変えずに、理由を付けた新しい値を承認待ちの記録として持つ（T-INV-01・06）。登録は現在状態を導出し直さない。
 * 別の追跡管理者が承認すると反映し（Bolt 74）、反映済みの訂正の値を重ねた「効く値」の列で現在状態などを決め直す（ADR-026）。{@link #milestones()}
 * は効く値で、原実績の値は {@link #recordedMilestones()}（保存と訂正前の表示だけが使う）。実績を足す・採用する操作は原実績の列を書き換える。
 */
@AggregateRoot
@CoreConcept
public final class TrackingRecord {

    private static final long INITIAL_AGGREGATE_VERSION = 0;
    private static final int DISMISSAL_REASON_MAX_LENGTH = 4000;
    private static final CurrentStatusDeriver DERIVER = new CurrentStatusDeriver();
    private static final MilestoneSequenceRule SEQUENCE = new MilestoneSequenceRule();
    private static final LatestEstimateRule ESTIMATE = new LatestEstimateRule();
    private static final NextExpectedMilestoneRule NEXT_EXPECTED = new NextExpectedMilestoneRule();
    private static final VoyageArrivalRule VOYAGE_ARRIVAL = new VoyageArrivalRule();
    private static final CorrectionRegistrationRule CORRECTION = new CorrectionRegistrationRule();
    private static final DraftRevisionRule DRAFT_REVISION = new DraftRevisionRule();
    private static final CorrectionStateRule CORRECTION_STATE = new CorrectionStateRule();
    /** 影響を確かめるだけのときの仮の承認者（保存しない）。 */
    private static final UserId PREVIEW_APPROVER = new UserId(new UUID(0, 0));

    private final TrackingNumber trackingNumber;
    private final UUID bookingId;
    private final CompanyId shipperCompanyId;
    private final CompanyId consigneeCompanyId;
    private final TrackedBookingStatus bookingStatus;
    private final Schedule schedule;
    private final TrackingStatus currentStatus;
    private final OptionalInt statusBasisMilestoneNo;
    private final Optional<UnderReviewReason> underReviewReason;
    /** 原実績と訂正。 */
    private final MilestoneLog log;
    /** 効く値の列（{@code log} から作る。読み手はこちらを読む）。 */
    private final List<Milestone> milestones;

    private final UtcInstant originalEta;
    private final LatestEstimate latestEstimate;
    private final Optional<UtcInstant> lastAcquiredAt;
    private final Optional<UtcInstant> nextExpectedAt;
    private final Optional<VoyageArrival> voyageArrival;
    private final UtcInstant startedAt;
    private final long aggregateVersion;

    @SuppressWarnings("java:S107") // 保存されている状態から組み立てるため、集約の値をすべて受け取る
    private TrackingRecord(
            TrackingNumber trackingNumber,
            UUID bookingId,
            CompanyId shipperCompanyId,
            CompanyId consigneeCompanyId,
            TrackedBookingStatus bookingStatus,
            Schedule schedule,
            DerivedStatus current,
            MilestoneLog log,
            UtcInstant originalEta,
            LatestEstimate latestEstimate,
            Optional<UtcInstant> lastAcquiredAt,
            Optional<UtcInstant> nextExpectedAt,
            Optional<VoyageArrival> voyageArrival,
            UtcInstant startedAt,
            long aggregateVersion) {
        this.trackingNumber = Objects.requireNonNull(trackingNumber, "trackingNumber");
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.shipperCompanyId = Objects.requireNonNull(shipperCompanyId, "shipperCompanyId");
        this.consigneeCompanyId = Objects.requireNonNull(consigneeCompanyId, "consigneeCompanyId");
        this.bookingStatus = Objects.requireNonNull(bookingStatus, "bookingStatus");
        this.schedule = Objects.requireNonNull(schedule, "schedule");
        // 現在状態と確認中の理由がそろうことは DerivedStatus が守る（表の CHECK ck_tracking_record_under_review と同じ規則。Bolt 39gc）
        this.currentStatus = current.status();
        this.statusBasisMilestoneNo = current.basisMilestoneNo();
        this.underReviewReason = current.underReviewReason();
        this.log = Objects.requireNonNull(log, "log");
        this.milestones = List.copyOf(log.effective());
        this.originalEta = Objects.requireNonNull(originalEta, "originalEta");
        this.latestEstimate = Objects.requireNonNull(latestEstimate, "latestEstimate");
        this.lastAcquiredAt = Objects.requireNonNull(lastAcquiredAt, "lastAcquiredAt");
        this.nextExpectedAt = Objects.requireNonNull(nextExpectedAt, "nextExpectedAt");
        this.voyageArrival = Objects.requireNonNull(voyageArrival, "voyageArrival");
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
        this.aggregateVersion = aggregateVersion;
        for (int i = 0; i < this.milestones.size(); i++) {
            if (this.milestones.get(i).milestoneNo() != i + 1) {
                throw new IllegalArgumentException("主要実績の実績番号は 1 からの連番です: " + trackingNumber.value());
            }
        }
        // 当初の到着予定は予定の最後の到着と同じ、現在状態の根拠の実績番号は実績にある（Bolt 40-1 の M1。H2 の表には外部キーがない）
        if (!originalEta.equals(schedule.finalArrival())) {
            throw new IllegalArgumentException("当初の到着予定が予定の最後の到着と合いません: " + trackingNumber.value());
        }
        if (this.statusBasisMilestoneNo.isPresent()
                && this.milestones.stream()
                        .noneMatch(milestone -> milestone.milestoneNo() == this.statusBasisMilestoneNo.getAsInt())) {
            throw new IllegalArgumentException("現在状態の根拠の実績番号が実績にありません: " + trackingNumber.value());
        }
        // 見込みと根拠の一致（Bolt 39g4c の行 5）。組み立て・開始・導出のすべての経路に効く。表の CHECK ck_tracking_record_latest_eta_basis と
        // PostgreSQL の外部キーが同じ規則の一部を守る（実績の状態と予定の時点は集約だけの規則）
        latestEstimate.basis().ifPresent(basis -> {
            if (!isConsistent(basis)) {
                throw new IllegalArgumentException("最新の到着見込みが見込みの根拠と合いません: " + trackingNumber.value() + "、" + basis);
            }
        });
    }

    /** 見込みが根拠と合うか（当初なら当初の到着予定、航海なら航海の到着予定、到着の実績なら発生時刻、出発・積替の実績なら当初以上で予定の時点に結ぶ）。 */
    private boolean isConsistent(LatestEstimateBasis basis) {
        UtcInstant at = latestEstimate.at();
        return switch (basis.kind()) {
            case ORIGINAL_ETA -> at.equals(originalEta);
            case VOYAGE_ARRIVAL ->
                voyageArrival
                        .flatMap(VoyageArrival::arrivalAt)
                        .filter(at::equals)
                        .isPresent();
            case MILESTONE ->
                adoptedMilestone(basis.milestoneNo().getAsInt())
                        .filter(milestone -> schedule.pointOf(milestone.kind(), milestone.location())
                                .isPresent())
                        .map(milestone -> milestone.kind() == MilestoneKind.ARRIVAL
                                ? at.equals(milestone.occurredAt())
                                : !at.instant().isBefore(originalEta.instant()))
                        .orElse(false);
        };
    }

    private Optional<Milestone> adoptedMilestone(int milestoneNo) {
        return milestones.stream()
                .filter(milestone ->
                        milestone.milestoneNo() == milestoneNo && milestone.state() == MilestoneState.ADOPTED)
                .findFirst();
    }

    /**
     * 予定を採用して追跡を始める（ADR-015）。
     *
     * @param trackingNumber 予約が発行した追跡番号
     * @param bookingId 予約 ID
     * @param shipperCompanyId 荷主企業 ID
     * @param consigneeCompanyId 荷受人企業 ID
     * @param schedule 確定した経路版の区間の予定
     * @param startedAt 開始時刻
     * @return 追跡記録と DE-22
     */
    public static TrackingStart start(
            TrackingNumber trackingNumber,
            UUID bookingId,
            CompanyId shipperCompanyId,
            CompanyId consigneeCompanyId,
            Schedule schedule,
            UtcInstant startedAt) {
        Objects.requireNonNull(schedule, "schedule");
        TrackingRecord trackingRecord = new TrackingRecord(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                TrackedBookingStatus.CONFIRMED,
                schedule,
                new DerivedStatus(TrackingStatus.PICKUP_SCHEDULED, OptionalInt.empty()),
                new MilestoneLog(List.of(), List.of(), List.of()),
                schedule.finalArrival(),
                // 実績も航海の到着予定もないので、見込みは当初の到着予定で根拠も当初の到着予定（規則の 1 回の評価。Bolt 39g4c）
                estimateOf(schedule, List.of(), Optional.empty()),
                Optional.empty(),
                nextExpectedOf(schedule, List.of()),
                Optional.empty(),
                startedAt,
                INITIAL_AGGREGATE_VERSION);
        return new TrackingStart(
                trackingRecord,
                new TrackingStarted(trackingNumber.value(), bookingId, startedAt, trackingRecord.aggregateVersion));
    }

    /**
     * 保存されている状態から組み立てる（リポジトリが使う）。現在状態が確認中なら理由を持つ（Bolt 39gc）。最新の到着見込みと最終取得時刻（Bolt 39g3）と
     * 次の予定の実績の予定時刻（Bolt 39g4）と航海の到着予定（Bolt 39g4b）と見込みの根拠（Bolt 39g4c。見込みと合わなければ拒む）は保存した値をそのまま持つ。
     */
    @SuppressWarnings("java:S107") // 保存されている状態から組み立てるため、集約の値をすべて受け取る
    public static TrackingRecord reconstitute(
            TrackingNumber trackingNumber,
            UUID bookingId,
            CompanyId shipperCompanyId,
            CompanyId consigneeCompanyId,
            TrackedBookingStatus bookingStatus,
            Schedule schedule,
            TrackingStatus currentStatus,
            OptionalInt statusBasisMilestoneNo,
            Optional<UnderReviewReason> underReviewReason,
            MilestoneLog log,
            UtcInstant originalEta,
            UtcInstant latestEta,
            Optional<LatestEstimateBasis> latestEstimateBasis,
            Optional<UtcInstant> lastAcquiredAt,
            Optional<UtcInstant> nextExpectedAt,
            Optional<VoyageArrival> voyageArrival,
            UtcInstant startedAt,
            long aggregateVersion) {
        return new TrackingRecord(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                bookingStatus,
                schedule,
                new DerivedStatus(currentStatus, statusBasisMilestoneNo, underReviewReason),
                log,
                originalEta,
                new LatestEstimate(latestEta, latestEstimateBasis),
                lastAcquiredAt,
                nextExpectedAt,
                voyageArrival,
                startedAt,
                aggregateVersion);
    }

    /** 訂正のない保存されている状態から組み立てる。 */
    @SuppressWarnings("java:S107") // 保存されている状態から組み立てるため、集約の値をすべて受け取る
    public static TrackingRecord reconstitute(
            TrackingNumber trackingNumber,
            UUID bookingId,
            CompanyId shipperCompanyId,
            CompanyId consigneeCompanyId,
            TrackedBookingStatus bookingStatus,
            Schedule schedule,
            TrackingStatus currentStatus,
            OptionalInt statusBasisMilestoneNo,
            Optional<UnderReviewReason> underReviewReason,
            List<Milestone> milestones,
            UtcInstant originalEta,
            UtcInstant latestEta,
            Optional<LatestEstimateBasis> latestEstimateBasis,
            Optional<UtcInstant> lastAcquiredAt,
            Optional<UtcInstant> nextExpectedAt,
            Optional<VoyageArrival> voyageArrival,
            UtcInstant startedAt,
            long aggregateVersion) {
        return reconstitute(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                bookingStatus,
                schedule,
                currentStatus,
                statusBasisMilestoneNo,
                underReviewReason,
                new MilestoneLog(milestones, List.of(), List.of()),
                originalEta,
                latestEta,
                latestEstimateBasis,
                lastAcquiredAt,
                nextExpectedAt,
                voyageArrival,
                startedAt,
                aggregateVersion);
    }

    /** 見込みの根拠のない保存されている状態から組み立てる（Bolt 39g4c の前の形。見込みの根拠は空）。 */
    @SuppressWarnings("java:S107") // 保存されている状態から組み立てるため、集約の値をすべて受け取る
    public static TrackingRecord reconstitute(
            TrackingNumber trackingNumber,
            UUID bookingId,
            CompanyId shipperCompanyId,
            CompanyId consigneeCompanyId,
            TrackedBookingStatus bookingStatus,
            Schedule schedule,
            TrackingStatus currentStatus,
            OptionalInt statusBasisMilestoneNo,
            Optional<UnderReviewReason> underReviewReason,
            List<Milestone> milestones,
            UtcInstant originalEta,
            UtcInstant latestEta,
            Optional<UtcInstant> lastAcquiredAt,
            Optional<UtcInstant> nextExpectedAt,
            Optional<VoyageArrival> voyageArrival,
            UtcInstant startedAt,
            long aggregateVersion) {
        return reconstitute(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                bookingStatus,
                schedule,
                currentStatus,
                statusBasisMilestoneNo,
                underReviewReason,
                milestones,
                originalEta,
                latestEta,
                Optional.empty(),
                lastAcquiredAt,
                nextExpectedAt,
                voyageArrival,
                startedAt,
                aggregateVersion);
    }

    /** 航海の到着予定のない保存されている状態から組み立てる（Bolt 39g4b の前の形。航海の到着予定は空）。 */
    @SuppressWarnings("java:S107") // 保存されている状態から組み立てるため、集約の値をすべて受け取る
    public static TrackingRecord reconstitute(
            TrackingNumber trackingNumber,
            UUID bookingId,
            CompanyId shipperCompanyId,
            CompanyId consigneeCompanyId,
            TrackedBookingStatus bookingStatus,
            Schedule schedule,
            TrackingStatus currentStatus,
            OptionalInt statusBasisMilestoneNo,
            Optional<UnderReviewReason> underReviewReason,
            List<Milestone> milestones,
            UtcInstant originalEta,
            UtcInstant latestEta,
            Optional<UtcInstant> lastAcquiredAt,
            Optional<UtcInstant> nextExpectedAt,
            UtcInstant startedAt,
            long aggregateVersion) {
        return reconstitute(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                bookingStatus,
                schedule,
                currentStatus,
                statusBasisMilestoneNo,
                underReviewReason,
                milestones,
                originalEta,
                latestEta,
                lastAcquiredAt,
                nextExpectedAt,
                Optional.empty(),
                startedAt,
                aggregateVersion);
    }

    /** 次の予定の実績の予定時刻のない保存されている状態から組み立てる（Bolt 39g4 の前の形。次の予定の実績の予定時刻は空）。 */
    @SuppressWarnings("java:S107") // 保存されている状態から組み立てるため、集約の値をすべて受け取る
    public static TrackingRecord reconstitute(
            TrackingNumber trackingNumber,
            UUID bookingId,
            CompanyId shipperCompanyId,
            CompanyId consigneeCompanyId,
            TrackedBookingStatus bookingStatus,
            Schedule schedule,
            TrackingStatus currentStatus,
            OptionalInt statusBasisMilestoneNo,
            Optional<UnderReviewReason> underReviewReason,
            List<Milestone> milestones,
            UtcInstant originalEta,
            UtcInstant latestEta,
            Optional<UtcInstant> lastAcquiredAt,
            UtcInstant startedAt,
            long aggregateVersion) {
        return reconstitute(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                bookingStatus,
                schedule,
                currentStatus,
                statusBasisMilestoneNo,
                underReviewReason,
                milestones,
                originalEta,
                latestEta,
                lastAcquiredAt,
                Optional.empty(),
                startedAt,
                aggregateVersion);
    }

    /** 確認中でなく最終取得時刻のない保存されている状態から組み立てる（確認中の理由と最終取得時刻を持たない。Bolt 39gc・39g3 の前の形）。 */
    @SuppressWarnings("java:S107") // 保存されている状態から組み立てるため、集約の値をすべて受け取る
    public static TrackingRecord reconstitute(
            TrackingNumber trackingNumber,
            UUID bookingId,
            CompanyId shipperCompanyId,
            CompanyId consigneeCompanyId,
            TrackedBookingStatus bookingStatus,
            Schedule schedule,
            TrackingStatus currentStatus,
            OptionalInt statusBasisMilestoneNo,
            List<Milestone> milestones,
            UtcInstant originalEta,
            UtcInstant latestEta,
            UtcInstant startedAt,
            long aggregateVersion) {
        return reconstitute(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                bookingStatus,
                schedule,
                currentStatus,
                statusBasisMilestoneNo,
                Optional.empty(),
                milestones,
                originalEta,
                latestEta,
                Optional.empty(),
                startedAt,
                aggregateVersion);
    }

    /**
     * 出典と発生時刻を伴う主要実績を登録する（US-12 AC1〜AC5。Bolt 26b・39gc）。同じ出典識別子（出典の種類と参照）の実績があれば、新しい実績を作らず
     * 既存の実績を返す（T-INV-02）。判定の順は、同じ出典 → 取消済み（拒否。T-INV-04） → 未来の発生時刻（拒否。T-INV-13） → 完了後（保持のみ。現在状態を
     * 変えない。T-INV-05） → 時系列に反する（確認中。T-INV-03） → 採用（W7 CP8。拒否を先に、状態の選び分けを後にする）。採用と確認中は現在状態を導出し直す
     * （T-INV-08）。
     *
     * @param kind 種類
     * @param location 場所
     * @param occurredAt 発生時刻
     * @param source 出典
     * @param registrant 登録者
     * @param registeredAt 登録時刻
     * @return 実績を足した追跡記録と登録した実績、または元の追跡記録と同じ出典の既存の実績
     * @throws MilestoneRegistrationRejected 取消済みの予約、または発生時刻が登録時刻より後
     */
    public MilestoneRegistration registerMilestone(
            MilestoneKind kind,
            Location location,
            UtcInstant occurredAt,
            Source source,
            UserId registrant,
            UtcInstant registeredAt) {
        Optional<Milestone> sameSource = milestoneOf(source);
        if (sameSource.isPresent()) {
            return MilestoneRegistration.withoutEvent(this, sameSource.get(), true);
        }
        if (bookingStatus == TrackedBookingStatus.CANCELLED) {
            throw new MilestoneRegistrationRejected(
                    MilestoneRejectionReason.BOOKING_CANCELLED, "取消済みの予約には主要実績を登録できません: " + trackingNumber.value());
        }
        if (occurredAt.instant().isAfter(registeredAt.instant())) {
            throw new MilestoneRegistrationRejected(
                    MilestoneRejectionReason.OCCURRED_IN_FUTURE, "発生時刻が登録時刻より後の実績は登録できません: " + occurredAt.instant());
        }
        int milestoneNo = milestones.size() + 1;
        if (isCompleted()) {
            Milestone retained = new Milestone(
                    milestoneNo,
                    kind,
                    location,
                    occurredAt,
                    source,
                    MilestoneState.RETAINED_ONLY,
                    registrant,
                    registeredAt);
            return MilestoneRegistration.withoutEvent(
                    withMilestones(milestonesPlus(retained), current()), retained, false);
        }
        Milestone adopted = new Milestone(
                milestoneNo, kind, location, occurredAt, source, MilestoneState.ADOPTED, registrant, registeredAt);
        Milestone milestone = SEQUENCE.isOutOfSequence(adopted, milestones)
                ? new Milestone(
                        milestoneNo,
                        kind,
                        location,
                        occurredAt,
                        source,
                        MilestoneState.UNDER_REVIEW,
                        registrant,
                        registeredAt)
                : adopted;
        TrackingRecord registered = derivedWith(milestonesPlus(milestone));
        return new MilestoneRegistration(
                registered,
                milestone,
                false,
                placedUnderReview(registered, milestone, registeredAt),
                pickupAdopted(milestone, registrant),
                deliveryConfirmed(milestone, registrant));
    }

    /**
     * DE-13 の値を受け取る（US-12 AC4・AC5 の取り込みの分。Bolt 39g）。判定の順は、同じ出典 → 取消済み → 完了後 → 通常（決定 (7)。同じ出典を先に見るので、受けた後に
     * 状態が変わってから再配信されても結果が変わらない）。取消済みは実績を作らず、完了後は保持のみ、それ以外は下書きで足す。どちらも現在状態と根拠の実績番号を変えない
     * （T-INV-05・T-INV-08）。発生時刻が受けた時刻より後でも受ける（T-INV-13 は追跡管理者の登録の規則）。
     *
     * @param external 採用した主要実績の値
     * @param receivedAt 受けた時刻（実績の登録時刻）
     * @return 受け取りの結果
     */
    public ExternalMilestoneReceipt receiveExternalMilestone(ExternalMilestone external, UtcInstant receivedAt) {
        Optional<Milestone> sameSource = milestoneOf(external.source());
        if (sameSource.isPresent()) {
            return new ExternalMilestoneReceipt.AlreadyReceived(sameSource.get());
        }
        if (bookingStatus == TrackedBookingStatus.CANCELLED) {
            return new ExternalMilestoneReceipt.BookingCancelled();
        }
        Milestone milestone = new Milestone(
                milestones.size() + 1,
                external.kind(),
                external.location(),
                external.occurredAt(),
                external.source(),
                isCompleted() ? MilestoneState.RETAINED_ONLY : MilestoneState.DRAFT,
                external.operator(),
                receivedAt,
                external.origin());
        return new ExternalMilestoneReceipt.Received(withMilestones(milestonesPlus(milestone), current()), milestone);
    }

    /**
     * 最後の区間の航海の採用値（DE-12）を受け取る（Bolt 39g4b。【業務の判断】(at)・(au)・(av)、T-INV-10）。判定の順は、最後の区間の航海でない → 取消済み → 完了後 →
     * 保存した公開の順より厳密に新しくない（同じ順は再配信、古い順は遅れて届いた配信）で、どれも変えない。受けるときは自分の予定で航海の到着予定を結び（結べなければ
     * 空にし、公開の順は進める）、最新の到着見込みと最終取得時刻だけを導き直す（現在状態・根拠の実績番号・次の予定の実績の予定時刻は保存した値のまま）。版は
     * リポジトリが保存のときに増やす。
     *
     * @param voyageNumber 航海番号
     * @param portCalls 寄港の並び（運航の順）
     * @param order 知らせの公開の順
     * @return 受けた追跡記録（変えないときは空）
     */
    public Optional<TrackingRecord> receiveVoyageArrival(
            String voyageNumber, List<VoyagePortCall> portCalls, PublicationOrder order) {
        boolean finalLegVoyage = schedule.legs().getLast().voyageNumber().equals(voyageNumber);
        boolean newer =
                voyageArrival.map(saved -> order.isNewerThan(saved.order())).orElse(true);
        if (!finalLegVoyage || bookingStatus == TrackedBookingStatus.CANCELLED || isCompleted() || !newer) {
            return Optional.empty();
        }
        Optional<VoyageArrival> received =
                Optional.of(new VoyageArrival(VOYAGE_ARRIVAL.bind(schedule, portCalls), order));
        return Optional.of(withMilestones(
                log.recorded(),
                current(),
                estimateOf(schedule, milestones, received),
                lastAcquiredOf(milestones, received),
                nextExpectedAt,
                received));
    }

    /**
     * 外部原本から受けた下書きと判断済み（採用・確認中）の実績を組に分ける（Bolt 39gb。【業務の判断】(aa)。確認中は Bolt 39gc の【業務の判断】(ai)）。組は
     * 追跡番号の中で情報源 ID・外部 ID ごと。保持のみと手入力の実績は入れない。組の並びは組の最初の実績番号の順。
     */
    public List<MilestoneGroup> groupsOf() {
        Map<List<Object>, List<Milestone>> grouped = new LinkedHashMap<>();
        for (Milestone milestone : milestones) {
            ExternalOrigin origin = milestone.externalOrigin();
            if (origin != null && MilestoneGroup.isGroupState(milestone.state())) {
                grouped.computeIfAbsent(List.of(origin.dataSourceId(), origin.externalId()), key -> new ArrayList<>())
                        .add(milestone);
            }
        }
        return grouped.values().stream()
                .map(members -> new MilestoneGroup(
                        members.getFirst().externalOrigin().dataSourceId(),
                        members.getFirst().externalOrigin().externalId(),
                        members))
                .toList();
    }

    /** 置き換えられた下書きか（組の下書きで候補でない。S-12 に「後から公開された原本に置き換えられました」と示す。Bolt 39gb の行 43）。 */
    public boolean isSupersededDraft(Milestone milestone) {
        return groupOf(milestone).map(group -> group.isSuperseded(milestone)).orElse(false);
    }

    private Optional<MilestoneGroup> groupOf(Milestone milestone) {
        return groupsOf().stream()
                .filter(group -> group.members().contains(milestone))
                .findFirst();
    }

    /**
     * 追跡管理者が候補の下書きを採用する（US-12 AC1・AC2 の外部の分。Bolt 39gb）。採用すると現在状態と根拠の実績番号を導出し直す（T-INV-08）。実績は消えず増えない。
     * 判定の順は、候補でない → 取消済み → 完了後 → 判断済み（採用・確認中）と同じ値（何もしない） → 判断済みと値が違う（T-INV-06 を素通りさせない） →
     * 未来の発生時刻（T-INV-13 の採用の分） → 時系列に反する（確認中に移す。採用者と採用時刻は残す。T-INV-03。Bolt 39gc） → 採用。
     * 判定は純粋なので、画面は同じ操作を試して採用のボタンと理由を出し分ける。版はリポジトリが保存のときに増やす。
     *
     * @param milestoneNo 採用する実績の実績番号
     * @param adopter 採用者
     * @param adoptedAt 採用時刻
     * @return 採用の結果
     */
    public MilestoneAdoption adoptCandidate(int milestoneNo, UserId adopter, UtcInstant adoptedAt) {
        Optional<Milestone> target = milestones.stream()
                .filter(milestone -> milestone.milestoneNo() == milestoneNo)
                .findFirst();
        Optional<MilestoneGroup> candidateGroup =
                target.flatMap(this::groupOf).filter(group -> group.candidate().equals(target));
        if (candidateGroup.isEmpty()) {
            return new MilestoneAdoption.Rejected(AdoptionRejectionReason.NOT_CANDIDATE);
        }
        if (bookingStatus == TrackedBookingStatus.CANCELLED) {
            return new MilestoneAdoption.Rejected(AdoptionRejectionReason.BOOKING_CANCELLED);
        }
        if (isCompleted()) {
            return new MilestoneAdoption.Rejected(AdoptionRejectionReason.TRACKING_COMPLETED);
        }
        MilestoneGroup group = candidateGroup.get();
        Milestone candidate = group.candidate().orElseThrow();
        Optional<Milestone> adopted = group.adopted();
        if (adopted.isPresent()) {
            return adopted.get().hasSameValueAs(candidate)
                    ? new MilestoneAdoption.SameAsAdopted(adopted.get())
                    : new MilestoneAdoption.Rejected(AdoptionRejectionReason.CONFLICTS_WITH_ADOPTED, adopted);
        }
        if (candidate.occurredAt().instant().isAfter(adoptedAt.instant())) {
            return new MilestoneAdoption.Rejected(AdoptionRejectionReason.OCCURRED_IN_FUTURE);
        }
        boolean outOfSequence = SEQUENCE.isOutOfSequence(candidate, milestones);
        // 決めるのは原実績の行（効く値の行を書き戻すと、取り込んだ値が直した値に置き換わる。ADR-026）
        TrackingRecord after = derivedWith(log.recorded().stream()
                .map(milestone -> milestone.milestoneNo() == milestoneNo
                        ? decided(milestone, outOfSequence, adopter, adoptedAt)
                        : milestone)
                .toList());
        Milestone adoptedMilestone = after.milestones.get(milestoneNo - 1);
        return new MilestoneAdoption.Adopted(
                after,
                adoptedMilestone,
                placedUnderReview(after, adoptedMilestone, adoptedAt),
                pickupAdopted(adoptedMilestone, adopter),
                deliveryConfirmed(adoptedMilestone, adopter));
    }

    /**
     * 完了後か（予約状態が完了か、採用済みの実績から導いた状態が引渡し済み。【業務の判断】(ad)、T-INV-05）。Bolt 39gc で現在状態から読み替えた
     * （確認中は現在状態を確認中にするので、現在状態を見ると確認中の間に引渡しを採用した追跡が完了後にならない。【前の決定の変更】(14)）。
     */
    private static Milestone decided(Milestone milestone, boolean outOfSequence, UserId adopter, UtcInstant adoptedAt) {
        return outOfSequence ? milestone.adoptUnderReview(adopter, adoptedAt) : milestone.adopt(adopter, adoptedAt);
    }

    /**
     * 再設計で確定した新しい経路版へ予定を置き換える（US-08 AC1、T-INV-08・T-INV-10。Bolt 84-3）。新しい経路版の区間の列は、実行済みの区間を
     * 変えずに未実行の区間だけを置き換えたもので、採用済みの出発の実績がある区間まで（最後に結んだ区間まで）は今の予定と同じでなければならない
     * （違えば置き換えない）。置き換えると予定と当初の到着予定（新しい経路版の到着予定）を新しくし、現在状態・最新の到着見込み・次の予定の実績の
     * 予定時刻を導出し直す。実績は変えない（結べなくなる実績は残り、予定に結ばない扱いになる）。最後の区間の航海か揚地が変わるときは、保存した
     * 航海の到着予定を持ち越さない。判定の順は、取消済み → 完了後 → 案件と差し替え前の経路版 → 同じ経路版（何もしない） → 実行済みの区間の一致。
     * 版はリポジトリが保存のときに増やす。
     *
     * @param routingCaseNumber 案件番号の表記
     * @param previousRouteVersionNo 差し替え前の経路版番号
     * @param newSchedule 新しい経路版の予定（区間の全列）
     * @return 置き換えの結果
     */
    public ScheduleReassignmentChange reassignSchedule(
            String routingCaseNumber, int previousRouteVersionNo, Schedule newSchedule) {
        Objects.requireNonNull(newSchedule, "newSchedule");
        if (bookingStatus == TrackedBookingStatus.CANCELLED) {
            return new ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal.BOOKING_CANCELLED);
        }
        if (isCompleted()) {
            return new ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal.TRACKING_COMPLETED);
        }
        if (!schedule.routingCaseNumber().equals(routingCaseNumber)
                || !newSchedule.routingCaseNumber().equals(routingCaseNumber)) {
            return new ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal.PREVIOUS_VERSION_MISMATCH);
        }
        if (schedule.routeVersionNo() == newSchedule.routeVersionNo()) {
            return new ScheduleReassignmentChange.Unchanged();
        }
        if (schedule.routeVersionNo() != previousRouteVersionNo) {
            return new ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal.PREVIOUS_VERSION_MISMATCH);
        }
        int executed = executedLegCount();
        if (newSchedule.legs().size() < executed
                || !newSchedule
                        .legs()
                        .subList(0, executed)
                        .equals(schedule.legs().subList(0, executed))) {
            return new ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal.EXECUTED_LEG_CHANGED);
        }
        return new ScheduleReassignmentChange.Changed(withSchedule(newSchedule));
    }

    /** 採用済みの出発の実績を予定の時点に結んだ区間のうち、最後の区間までの区間数（実行済みの区間。Bolt 84-3 の計画 CP-843-2）。 */
    private int executedLegCount() {
        return milestones.stream()
                .filter(milestone ->
                        milestone.state() == MilestoneState.ADOPTED && milestone.kind() == MilestoneKind.DEPARTURE)
                .flatMap(milestone -> schedule.pointOf(milestone.kind(), milestone.location()).stream())
                .mapToInt(point -> point.legIndex() + 1)
                .max()
                .orElse(0);
    }

    /** 予定と当初の到着予定を差し替え、導いた値を導出し直した追跡記録（実績は変えない）。最後の区間の航海か揚地が変われば航海の到着予定は持ち越さない。 */
    private TrackingRecord withSchedule(Schedule newSchedule) {
        ScheduledLeg oldFinal = schedule.legs().getLast();
        ScheduledLeg newFinal = newSchedule.legs().getLast();
        Optional<VoyageArrival> carried = oldFinal.voyageNumber().equals(newFinal.voyageNumber())
                        && oldFinal.discharge().equals(newFinal.discharge())
                ? voyageArrival
                : Optional.empty();
        List<Milestone> effective = log.effective();
        return new TrackingRecord(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                bookingStatus,
                newSchedule,
                DERIVER.derive(effective),
                log,
                newSchedule.finalArrival(),
                estimateOf(newSchedule, effective, carried),
                lastAcquiredOf(effective, carried),
                isCompleted(bookingStatus, effective) ? Optional.empty() : nextExpectedOf(newSchedule, effective),
                carried,
                startedAt,
                aggregateVersion);
    }

    /** 完了した追跡か（予約状態が完了か、採用済みの実績から導いた状態が引渡し済み。承認の画面が影響を示すのにも使う。Bolt 76）。 */
    public boolean completed() {
        return isCompleted();
    }

    private boolean isCompleted() {
        return isCompleted(bookingStatus, milestones);
    }

    /** 完了後か（{@link #isCompleted()} と同じ規則を、差し替える実績の列で判定する。次の予定の実績の導出が使う。Bolt 39g4）。 */
    private static boolean isCompleted(TrackedBookingStatus bookingStatus, List<Milestone> milestones) {
        return bookingStatus == TrackedBookingStatus.COMPLETED
                || DERIVER.deriveFromAdopted(milestones).status() == TrackingStatus.DELIVERED;
    }

    /** 採用済みの実績だけから導いた状態（確認中の実績を見ない。完了後の判定と S-12 の確認中の理由の文。Bolt 39gc）。 */
    public TrackingStatus statusFromAdopted() {
        return DERIVER.deriveFromAdopted(milestones).status();
    }

    /** 確認中に入ったときだけ DE-18 を作る（すでに確認中なら空。集約の版は保存した後の版）。 */
    private Optional<TrackingPlacedUnderReview> placedUnderReview(
            TrackingRecord after, Milestone milestone, UtcInstant placedAt) {
        if (currentStatus == TrackingStatus.UNDER_REVIEW || after.currentStatus != TrackingStatus.UNDER_REVIEW) {
            return Optional.empty();
        }
        return Optional.of(new TrackingPlacedUnderReview(
                trackingNumber.value(),
                bookingId,
                after.underReviewReason.orElseThrow().name(),
                milestone.milestoneNo(),
                placedAt,
                aggregateVersion + 1,
                shipperCompanyId.value()));
    }

    /**
     * 状態が採用になった集荷の実績なら DE-09 を作る（追跡が確認中でも出す。確認中・保持のみ・下書きでは出さない。【業務の判断】(al)。Bolt 39g2）。集約の版は
     * 保存した後の版（DE-18 と同じ読み方）。
     */
    private Optional<PickupMilestoneAdopted> pickupAdopted(Milestone milestone, UserId operator) {
        if (!isAdopted(milestone, MilestoneKind.PICKUP)) {
            return Optional.empty();
        }
        return Optional.of(new PickupMilestoneAdopted(
                trackingNumber.value(),
                bookingId,
                milestone.milestoneNo(),
                milestone.occurredAt(),
                operator.value(),
                aggregateVersion + 1));
    }

    /** 状態が採用になった引渡しの実績なら DE-10 を作る（DE-09 と同じ規則。Bolt 39g2）。 */
    private Optional<DeliveryConfirmed> deliveryConfirmed(Milestone milestone, UserId operator) {
        if (!isAdopted(milestone, MilestoneKind.DELIVERY)) {
            return Optional.empty();
        }
        return Optional.of(new DeliveryConfirmed(
                trackingNumber.value(),
                bookingId,
                milestone.milestoneNo(),
                milestone.occurredAt(),
                operator.value(),
                aggregateVersion + 1));
    }

    private static boolean isAdopted(Milestone milestone, MilestoneKind kind) {
        return milestone.state() == MilestoneState.ADOPTED && milestone.kind() == kind;
    }

    private DerivedStatus current() {
        return new DerivedStatus(currentStatus, statusBasisMilestoneNo, underReviewReason);
    }

    /**
     * 実績を差し替え、現在状態と最新の到着見込みと最終取得時刻（Bolt 39g3）と次の予定の実績の予定時刻（Bolt 39g4）を導出し直した追跡記録。見込みと最終取得時刻は
     * 保存した航海の到着予定も使う（Bolt 39g4b）。
     */
    private TrackingRecord derivedWith(List<Milestone> newRecorded) {
        return derivedFrom(log.withRecorded(newRecorded));
    }

    /**
     * 実績の記録を差し替え、導いた値と合わせて 1 度で組み立てる（古い導いた値のまま組み立てると、見込みと根拠の確かめに合わない。Bolt 74）。
     * 導くのは効く値から（反映済みの訂正を重ねる）。
     */
    private TrackingRecord derivedFrom(MilestoneLog newLog) {
        List<Milestone> effective = newLog.effective();
        return new TrackingRecord(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                bookingStatus,
                schedule,
                DERIVER.derive(effective),
                newLog,
                originalEta,
                estimateOf(schedule, effective, voyageArrival),
                lastAcquiredOf(effective, voyageArrival),
                isCompleted(bookingStatus, effective) ? Optional.empty() : nextExpectedOf(schedule, effective),
                voyageArrival,
                startedAt,
                aggregateVersion);
    }

    /** 最新の到着見込みと見込みの根拠（採用の実績と航海の到着予定から規則の 1 回の評価で。【業務の判断】(at)・(aw)）。 */
    private static LatestEstimate estimateOf(
            Schedule schedule, List<Milestone> milestones, Optional<VoyageArrival> voyageArrival) {
        return ESTIMATE.estimateWithBasis(schedule, milestones, voyageArrival.flatMap(VoyageArrival::arrivalAt));
    }

    /** 次の予定の実績の予定時刻（最後の区間の到着を結んだら空。【業務の判断】(aq)）。 */
    private static Optional<UtcInstant> nextExpectedOf(Schedule schedule, List<Milestone> milestones) {
        return NEXT_EXPECTED.next(schedule, milestones).map(SchedulePoint::scheduledAt);
    }

    /**
     * 採用の実績の出典の取得時刻と、受けた最後の区間の航海の知らせの取得時刻（結べなくても。Bolt 39g4b。【業務の判断】(av)）のうち最も新しいもの（発生時刻の順と独立。
     * 下書き・確認中・保持のみは使わない。【業務の判断】(ap)）。
     */
    private static Optional<UtcInstant> lastAcquiredOf(
            List<Milestone> milestones, Optional<VoyageArrival> voyageArrival) {
        return java.util.stream.Stream.concat(
                        milestones.stream()
                                .filter(milestone -> milestone.state() == MilestoneState.ADOPTED)
                                .map(milestone -> milestone.source().acquiredAt()),
                        voyageArrival.map(arrival -> arrival.order().acquiredAt()).stream())
                .max(Comparator.comparing(UtcInstant::instant));
    }

    private List<Milestone> milestonesPlus(Milestone milestone) {
        List<Milestone> plus = new ArrayList<>(log.recorded());
        plus.add(milestone);
        return plus;
    }

    /**
     * 実績を差し替え、現在状態と最新の到着見込みと最終取得時刻と次の予定の実績の予定時刻を保存した値のまま持つ追跡記録（採用の実績が変わらない DE-13 の
     * 下書きと保持のみ）。
     */
    /**
     * 予約の取消しを反映する（ADR-024、B-INV-06。Bolt 65）。採用済みか確認中の実績があるか、予約状態が完了なら、貨物は動いたとして
     * 取り消さない。
     *
     * @return 反映の結果
     */
    public TrackingCancellation cancelBeforePickup() {
        if (bookingStatus == TrackedBookingStatus.CANCELLED) {
            return new TrackingCancellation.AlreadyCancelled();
        }
        if (cargoMoved()) {
            return new TrackingCancellation.CargoMoved();
        }
        return new TrackingCancellation.Cancelled(new TrackingRecord(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                TrackedBookingStatus.CANCELLED,
                schedule,
                new DerivedStatus(currentStatus, statusBasisMilestoneNo, underReviewReason),
                log,
                originalEta,
                latestEstimate,
                lastAcquiredAt,
                nextExpectedAt,
                voyageArrival,
                startedAt,
                aggregateVersion));
    }

    /** 貨物が動いたか。採用済みか確認中の実績があるか、予約状態が完了（下書きと保持のみは数えない。ADR-024）。 */
    public boolean cargoMoved() {
        return bookingStatus == TrackedBookingStatus.COMPLETED
                || milestones.stream()
                        .anyMatch(milestone -> milestone.state() == MilestoneState.ADOPTED
                                || milestone.state() == MilestoneState.UNDER_REVIEW);
    }

    private TrackingRecord withMilestones(List<Milestone> newMilestones, DerivedStatus newCurrent) {
        return withMilestones(newMilestones, newCurrent, latestEstimate, lastAcquiredAt, nextExpectedAt, voyageArrival);
    }

    private TrackingRecord withMilestones(
            List<Milestone> newMilestones,
            DerivedStatus newCurrent,
            LatestEstimate newLatestEstimate,
            Optional<UtcInstant> newLastAcquiredAt,
            Optional<UtcInstant> newNextExpectedAt,
            Optional<VoyageArrival> newVoyageArrival) {
        return new TrackingRecord(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                bookingStatus,
                schedule,
                newCurrent,
                log.withRecorded(newMilestones),
                originalEta,
                newLatestEstimate,
                newLastAcquiredAt,
                newNextExpectedAt,
                newVoyageArrival,
                startedAt,
                aggregateVersion);
    }

    /**
     * 主要実績の訂正を登録する（US-13 AC1〜AC3。Bolt 73）。原実績・現在状態・到着の見込みは変えず、承認待ちの訂正を足す（T-INV-01・06）。
     * 受け付けるかは {@link CorrectionRegistrationRule} が決める。何も書かないので、画面は確認の前に同じ操作を試せる。
     *
     * @param milestoneNo 対象の実績番号
     * @param value 訂正の値
     * @param reason 理由
     * @param registrant 登録者
     * @param registeredAt 登録時刻
     * @return 登録の結果
     */
    public CorrectionRegistration registerCorrection(
            int milestoneNo, CorrectedMilestoneValue value, String reason, UserId registrant, UtcInstant registeredAt) {
        Optional<Milestone> target = milestoneNumbered(milestoneNo);
        Optional<CorrectionRejectionReason> rejection =
                CORRECTION.rejection(bookingStatus, target, corrections(), value, reason, registeredAt);
        if (rejection.isPresent()) {
            return new CorrectionRegistration.Rejected(rejection.get());
        }
        Correction correction =
                Correction.pending(corrections().size() + 1, milestoneNo, value, reason, registrant, registeredAt);
        List<Correction> plus = new ArrayList<>(corrections());
        plus.add(correction);
        return new CorrectionRegistration.Registered(relogged(log.withCorrections(plus), current()), correction);
    }

    /**
     * 入力を見る前に、実績を訂正できない理由（画面が訂正の入口を出し分ける。登録と同じ判定。Bolt 73）。
     *
     * @param milestoneNo 実績番号
     * @return 訂正できない理由（訂正できるなら空）
     */
    public Optional<CorrectionRejectionReason> correctionBlocker(int milestoneNo) {
        return CORRECTION.targetRejection(bookingStatus, milestoneNumbered(milestoneNo), corrections());
    }

    private Optional<Milestone> milestoneNumbered(int milestoneNo) {
        return milestones.stream()
                .filter(milestone -> milestone.milestoneNo() == milestoneNo)
                .findFirst();
    }

    /**
     * 採用の前の下書き実績を直す（US-13 AC4、T-INV-07。Bolt 75）。二者確認は要らない。取り込んだ値は変えず、直した人と時刻を持つ修正を足して、
     * 効く値に重ねる。状態は下書きのままで、現在状態と到着の見込みは変えない。受け付けるかは {@link DraftRevisionRule} が決める。
     *
     * @param milestoneNo 対象の実績番号
     * @param value 直した後の値
     * @param reviser 直す人
     * @param revisedAt 直す時刻
     * @return 修正の結果
     */
    public DraftRevisionResult reviseDraft(
            int milestoneNo, CorrectedMilestoneValue value, UserId reviser, UtcInstant revisedAt) {
        Optional<DraftRevisionRefusal> refusal = draftRevisionBlocker(milestoneNo)
                .or(() -> DRAFT_REVISION.valueRejection(milestones.get(milestoneNo - 1), value, revisedAt));
        if (refusal.isPresent()) {
            return new DraftRevisionResult.Refused(refusal.get());
        }
        DraftRevision revision = new DraftRevision(draftRevisions().size() + 1, milestoneNo, value, reviser, revisedAt);
        return new DraftRevisionResult.Revised(relogged(log.plusRevision(revision), current()), revision);
    }

    /**
     * 値を入れる前に、実績の下書きを直せない理由（画面が修正の入口を出し分ける。修正と同じ判定。Bolt 75）。
     *
     * @param milestoneNo 実績番号
     * @return 直せない理由（直せるなら空）
     */
    public Optional<DraftRevisionRefusal> draftRevisionBlocker(int milestoneNo) {
        Optional<Milestone> target = milestoneNumbered(milestoneNo);
        boolean candidate =
                target.flatMap(this::groupOf).flatMap(MilestoneGroup::candidate).equals(target);
        return DRAFT_REVISION.targetRejection(bookingStatus, target, candidate);
    }

    /** 反映した訂正を重ねる前の値（取り込んだ値に下書きの修正を重ねたもの。画面の「訂正前の値」。Bolt 75）。 */
    public Milestone uncorrectedMilestone(int milestoneNo) {
        return log.uncorrected(milestoneNo);
    }

    /** 下書きの修正の列（修正番号の順。Bolt 75）。 */
    public List<DraftRevision> draftRevisions() {
        return log.draftRevisions();
    }

    /** 訂正の列（訂正番号の順。Bolt 73）。 */
    public List<Correction> corrections() {
        return log.corrections();
    }

    /** 原実績の列（値は登録したまま。保存の層と、訂正前の値を示す画面だけが使う。ADR-026。Bolt 74）。 */
    public List<Milestone> recordedMilestones() {
        return log.recorded();
    }

    /** 実績の記録だけを差し替え、導いた値を保存したまま持つ追跡記録。 */
    private TrackingRecord relogged(MilestoneLog newLog, DerivedStatus newCurrent) {
        return new TrackingRecord(
                trackingNumber,
                bookingId,
                shipperCompanyId,
                consigneeCompanyId,
                bookingStatus,
                schedule,
                newCurrent,
                newLog,
                originalEta,
                latestEstimate,
                lastAcquiredAt,
                nextExpectedAt,
                voyageArrival,
                startedAt,
                aggregateVersion);
    }

    /**
     * 承認待ちの訂正を承認して反映する（US-13 AC1・AC5。Bolt 74）。登録者本人は承認できない（T-INV-06）。反映の後、訂正した実績と確認中の実績の
     * 状態を決め直し（{@link CorrectionStateRule}）、現在状態などを効く値から導出し直す。取消済みの追跡と、反映で採用の集荷か引渡しがなくなる
     * 訂正は受け付けない（進んだ予約を戻せず、完了は取り消さない。台帳 D-180・D-183）。完了した追跡の訂正も、同じ条件で受け付ける（US-13 AC6。Bolt 76）。
     *
     * @param correctionNo 訂正番号
     * @param approver 承認者
     * @param approvedAt 承認時刻
     * @return 承認の結果
     */
    public CorrectionApproval approveCorrection(int correctionNo, UserId approver, UtcInstant approvedAt) {
        Optional<Correction> found = correctionNumbered(correctionNo);
        if (found.isEmpty()) {
            return rejectedApproval(CorrectionApprovalRejectionReason.NOT_FOUND);
        }
        Correction correction = found.get();
        if (!correction.isPending()) {
            return rejectedApproval(CorrectionApprovalRejectionReason.NOT_PENDING);
        }
        if (correction.registeredBy().equals(approver)) {
            return rejectedApproval(CorrectionApprovalRejectionReason.SELF_APPROVAL);
        }
        return apply(correction, approver, approvedAt);
    }

    /**
     * 承認待ちの訂正を反映した場合の結果（承認と同じ判定で、承認者の確かめを除く。画面が影響を示す。何も書かない）。
     *
     * @param correctionNo 訂正番号
     * @return 反映した場合の結果
     */
    public CorrectionApproval previewCorrection(int correctionNo) {
        return correctionNumbered(correctionNo)
                .filter(Correction::isPending)
                .map(correction -> apply(correction, PREVIEW_APPROVER, correction.registeredAt()))
                .orElseGet(() -> rejectedApproval(CorrectionApprovalRejectionReason.NOT_PENDING));
    }

    /**
     * 承認待ちの訂正を理由を付けて却下する（Bolt 74-1。台帳 D-181。仮）。登録した本人も却下できる（取り下げ）。値を変えないので、取消済みと完了した
     * 追跡の承認待ちも却下できる。却下した後は、同じ実績に次の訂正を登録できる。
     *
     * @param correctionNo 訂正番号
     * @param dismisser 却下する追跡管理者
     * @param reason 却下の理由
     * @param dismissedAt 却下の時刻
     * @return 却下の結果
     */
    public CorrectionDismissalResult dismissCorrection(
            int correctionNo, UserId dismisser, String reason, UtcInstant dismissedAt) {
        Optional<Correction> found = correctionNumbered(correctionNo);
        if (found.isEmpty()) {
            return refusedDismissal(CorrectionDismissalRefusal.NOT_FOUND);
        }
        if (!found.get().isPending()) {
            return refusedDismissal(CorrectionDismissalRefusal.NOT_PENDING);
        }
        if (reason.isBlank()) {
            return refusedDismissal(CorrectionDismissalRefusal.REASON_REQUIRED);
        }
        if (reason.length() > DISMISSAL_REASON_MAX_LENGTH) {
            return refusedDismissal(CorrectionDismissalRefusal.REASON_TOO_LONG);
        }
        Correction dismissed = found.get().dismissed(new CorrectionDismissal(dismisser, dismissedAt, reason));
        TrackingRecord after = relogged(
                log.withCorrections(corrections().stream()
                        .map(correction ->
                                correction.correctionNo() == dismissed.correctionNo() ? dismissed : correction)
                        .toList()),
                current());
        return new CorrectionDismissalResult.Dismissed(after, dismissed);
    }

    private static CorrectionDismissalResult refusedDismissal(CorrectionDismissalRefusal reason) {
        return new CorrectionDismissalResult.Refused(reason);
    }

    private Optional<Correction> correctionNumbered(int correctionNo) {
        return corrections().stream()
                .filter(correction -> correction.correctionNo() == correctionNo)
                .findFirst();
    }

    private static CorrectionApproval rejectedApproval(CorrectionApprovalRejectionReason reason) {
        return new CorrectionApproval.Rejected(reason);
    }

    private CorrectionApproval apply(Correction pending, UserId approver, UtcInstant approvedAt) {
        if (bookingStatus == TrackedBookingStatus.CANCELLED) {
            return rejectedApproval(CorrectionApprovalRejectionReason.BOOKING_CANCELLED);
        }
        Correction applied = pending.applied(approver, approvedAt);
        MilestoneLog corrected = log.withCorrections(corrections().stream()
                .map(correction -> correction.correctionNo() == applied.correctionNo() ? applied : correction)
                .toList());
        List<Milestone> restated = restated(corrected, applied.milestoneNo());
        TrackingRecord after = derivedFrom(corrected.withRecorded(restated));
        if (losesAdopted(after, MilestoneKind.PICKUP)) {
            return rejectedApproval(CorrectionApprovalRejectionReason.REMOVES_PICKUP);
        }
        if (losesAdopted(after, MilestoneKind.DELIVERY)) {
            return rejectedApproval(CorrectionApprovalRejectionReason.REMOVES_DELIVERY);
        }
        return new CorrectionApproval.Approved(
                after,
                applied,
                after.statusBasisMilestoneNo.isPresent()
                        ? placedUnderReview(
                                after, after.milestones.get(after.statusBasisMilestoneNo.getAsInt() - 1), approvedAt)
                        : Optional.empty(),
                newlyAdopted(after, MilestoneKind.PICKUP).flatMap(milestone -> pickupAdopted(milestone, approver)),
                newlyAdopted(after, MilestoneKind.DELIVERY)
                        .flatMap(milestone -> deliveryConfirmed(milestone, approver)));
    }

    /** 訂正した実績と確認中の実績の状態を決め直した原実績の列。 */
    private static List<Milestone> restated(MilestoneLog corrected, int correctedMilestoneNo) {
        SortedSet<Integer> targets = new TreeSet<>();
        targets.add(correctedMilestoneNo);
        corrected.recorded().stream()
                .filter(milestone -> milestone.state() == MilestoneState.UNDER_REVIEW)
                .forEach(milestone -> targets.add(milestone.milestoneNo()));
        Map<Integer, MilestoneState> states = CORRECTION_STATE.restate(corrected.effective(), targets);
        return corrected.recorded().stream()
                .map(milestone -> states.containsKey(milestone.milestoneNo())
                        ? milestone.restated(states.get(milestone.milestoneNo()))
                        : milestone)
                .toList();
    }

    private boolean losesAdopted(TrackingRecord after, MilestoneKind kind) {
        return milestones.stream().anyMatch(milestone -> isAdopted(milestone, kind))
                && after.milestones.stream().noneMatch(milestone -> isAdopted(milestone, kind));
    }

    /** 反映の後に新しく採用のその種類になった実績（予約に知らせる）。 */
    private Optional<Milestone> newlyAdopted(TrackingRecord after, MilestoneKind kind) {
        return after.milestones.stream()
                .filter(milestone ->
                        isAdopted(milestone, kind) && !isAdopted(milestones.get(milestone.milestoneNo() - 1), kind))
                .findFirst();
    }

    /**
     * 荷主向けに表示する（ドメインモデルの「顧客向けに表示する(開示範囲) : 照会結果」の荷主の分。BR-07、T-INV-08・09。Bolt 27）。
     * 主要実績は採用済みだけを発生時刻の順（同じ時刻なら登録の順）に、荷主に見せてよい項目だけで示す。経路版などの社内の識別子は含めない。
     * 開示範囲（荷主・荷受人）で項目を分けるのは荷受人の照会（US-10）で足す。
     */
    public CustomerTrackingView customerView() {
        List<CustomerMilestone> adopted = milestones.stream()
                .filter(milestone -> milestone.state() == MilestoneState.ADOPTED)
                .sorted(Comparator.comparing(
                                (Milestone milestone) -> milestone.occurredAt().instant())
                        .thenComparingInt(Milestone::milestoneNo))
                .map(milestone -> new CustomerMilestone(
                        milestone.kind(), milestone.location(), milestone.occurredAt(), milestone.source()))
                .toList();
        return new CustomerTrackingView(
                trackingNumber,
                currentStatus,
                originalEta,
                latestEta(),
                lastAcquiredAt,
                schedule.legs(),
                adopted,
                nextExpectedAt,
                false,
                bookingStatus == TrackedBookingStatus.CANCELLED);
    }

    /** 同じ出典識別子（出典の種類と参照）の実績（T-INV-02）。取得時刻は識別子に含めない。 */
    private Optional<Milestone> milestoneOf(Source source) {
        return milestones.stream()
                .filter(milestone -> milestone.source().kind() == source.kind()
                        && milestone.source().reference().equals(source.reference()))
                .findFirst();
    }

    public TrackingNumber trackingNumber() {
        return trackingNumber;
    }

    public UUID bookingId() {
        return bookingId;
    }

    public CompanyId shipperCompanyId() {
        return shipperCompanyId;
    }

    public CompanyId consigneeCompanyId() {
        return consigneeCompanyId;
    }

    public TrackedBookingStatus bookingStatus() {
        return bookingStatus;
    }

    public Schedule schedule() {
        return schedule;
    }

    public TrackingStatus currentStatus() {
        return currentStatus;
    }

    /** 現在状態の根拠の実績番号（実績から導出していなければ空。Bolt 26b）。 */
    public OptionalInt statusBasisMilestoneNo() {
        return statusBasisMilestoneNo;
    }

    /** 確認中の理由（現在状態が確認中のときだけ。Bolt 39gc）。 */
    public Optional<UnderReviewReason> underReviewReason() {
        return underReviewReason;
    }

    /** 主要実績の列（実績番号の順。Bolt 26b）。 */
    public List<Milestone> milestones() {
        return milestones;
    }

    /** 当初の到着予定（確定した経路版。T-INV-10）。 */
    public UtcInstant originalEta() {
        return originalEta;
    }

    /** 最新の到着見込み（T-INV-10。Bolt 39g3 から採用の実績で動く）。 */
    public UtcInstant latestEta() {
        return latestEstimate.at();
    }

    /** 見込みの根拠（見込みと一緒に保存した値。Bolt 39g4c の前に見込みを決めて、まだ導き直していない追跡記録は空。【業務の判断】(aw)）。 */
    public Optional<LatestEstimateBasis> latestEstimateBasis() {
        return latestEstimate.basis();
    }

    /**
     * 見込みの根拠の実績を結んだ予定の時点（根拠が実績のときだけ。規則と同じ {@link Schedule#pointOf}。S-12 の「区間 n の出発の実績」の区間。Bolt 39g4c）。
     */
    public Optional<SchedulePoint> latestEstimateBasisPoint() {
        return latestEstimate
                .basis()
                .filter(basis -> basis.kind() == LatestEstimateBasis.Kind.MILESTONE)
                .flatMap(basis -> adoptedMilestone(basis.milestoneNo().getAsInt()))
                .flatMap(milestone -> schedule.pointOf(milestone.kind(), milestone.location()));
    }

    /**
     * 当初からの見込みの遅れ（最新の到着見込み − 当初の到着予定。Bolt 39g4c）。根拠が当初の到着予定・航海の到着予定・出発と積替の実績なら不変条件で 0 以上。
     * 到着の実績（早着）では負になりうる。画面は規則の加算の形を写さず、この値を書式にする（計画 決定 (5)）。
     */
    public Duration latestEstimateDelay() {
        return Duration.between(originalEta.instant(), latestEstimate.at().instant());
    }

    /**
     * 最終取得時刻（採用の実績の出典の取得時刻と、受けた最後の区間の航海の知らせの取得時刻のうち最も新しいもの。どちらもなければ空。Bolt 39g3、航海の知らせは
     * Bolt 39g4b）。
     */
    public Optional<UtcInstant> lastAcquiredAt() {
        return lastAcquiredAt;
    }

    /** 次の予定の実績の予定時刻（最後の区間の到着を採用したとき、完了後、Bolt 39g4 の前に始めて採用の実績が変わっていないときは空。Bolt 39g4）。 */
    public Optional<UtcInstant> nextExpectedAt() {
        return nextExpectedAt;
    }

    /** 最後の区間の航海の到着予定（受けた最後の知らせ。受けていなければ空。到着予定は結べなければ空。Bolt 39g4b）。 */
    public Optional<VoyageArrival> voyageArrival() {
        return voyageArrival;
    }

    /** 追跡を開始した時刻（追跡記録の作成時刻）。 */
    public UtcInstant startedAt() {
        return startedAt;
    }

    public long aggregateVersion() {
        return aggregateVersion;
    }
}
