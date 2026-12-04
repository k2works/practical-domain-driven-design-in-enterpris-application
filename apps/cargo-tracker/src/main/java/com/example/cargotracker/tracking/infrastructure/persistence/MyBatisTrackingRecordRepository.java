package com.example.cargotracker.tracking.infrastructure.persistence;

import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.domain.model.aggregates.ConcurrentTrackingRecordUpdateException;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissal;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevision;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalOrigin;
import com.example.cargotracker.tracking.domain.model.valueobjects.LatestEstimateBasis;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneLog;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import com.example.cargotracker.tracking.domain.model.valueobjects.PublicationOrder;
import com.example.cargotracker.tracking.domain.model.valueobjects.Schedule;
import com.example.cargotracker.tracking.domain.model.valueobjects.ScheduledLeg;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackedBookingStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingRecordSummary;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.UnderReviewReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.VoyageArrival;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 追跡記録のリポジトリの MyBatis 実装（ADR-015、T-INV-11。Bolt 25）。追跡記録と予定区間を同じトランザクションで追加する。予約 ID の
 * 一意制約（{@code uk_tracking_record_booking}）の違反は、そのまま例外にする（同時の DE-07 の負けた側。トランザクションを戻し、再配信で
 * 既存の追跡記録を見つけて何もしない）。作成時刻は追跡を開始した時刻。
 */
@Repository
public class MyBatisTrackingRecordRepository implements TrackingRecordRepository {

    /** 出典の一意制約（同じ出典の実績の同時の登録。T-INV-02。Bolt 39gb の P-6 で、この制約の違反だけを競合にする）。 */
    private static final String SOURCE_UNIQUE_KEY = "uk_milestone_source";

    private final TrackingRecordMapper mapper;
    private final Clock clock;

    public MyBatisTrackingRecordRepository(TrackingRecordMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public void save(TrackingRecord trackingRecord) {
        String trackingNumber = trackingRecord.trackingNumber().value();
        OffsetDateTime startedAt = offset(trackingRecord.startedAt());
        Schedule schedule = trackingRecord.schedule();
        TrackingRecordMapper.VoyageArrivalColumns voyageArrivalColumns = voyageArrivalColumns(trackingRecord);
        mapper.insertTrackingRecord(new TrackingRecordRow(
                trackingNumber,
                trackingRecord.bookingId(),
                trackingRecord.shipperCompanyId().value(),
                trackingRecord.consigneeCompanyId().value(),
                trackingRecord.bookingStatus().name(),
                schedule.routingCaseNumber(),
                schedule.routeVersionNo(),
                trackingRecord.currentStatus().name(),
                null,
                null,
                offset(trackingRecord.originalEta()),
                offset(trackingRecord.latestEta()),
                basisKind(trackingRecord),
                basisMilestoneNo(trackingRecord),
                trackingRecord
                        .lastAcquiredAt()
                        .map(MyBatisTrackingRecordRepository::offset)
                        .orElse(null),
                offsetOrNull(trackingRecord.nextExpectedAt()),
                voyageArrivalColumns.arrivalAt(),
                voyageArrivalColumns.publishedAt(),
                voyageArrivalColumns.acquiredAt(),
                voyageArrivalColumns.sourceRef(),
                trackingRecord.aggregateVersion(),
                startedAt,
                startedAt));
        List<ScheduledLeg> legs = schedule.legs();
        for (int i = 0; i < legs.size(); i++) {
            ScheduledLeg leg = legs.get(i);
            mapper.insertScheduledLeg(new ScheduledLegRow(
                    trackingNumber,
                    i + 1,
                    leg.voyageNumber(),
                    leg.load().unLocode(),
                    leg.discharge().unLocode(),
                    offset(leg.departureAt()),
                    offset(leg.arrivalAt())));
        }
    }

    @Override
    public void saveBookingStatus(TrackingRecord trackingRecord) {
        if (mapper.updateBookingStatus(
                        trackingRecord.trackingNumber().value(),
                        trackingRecord.aggregateVersion(),
                        trackingRecord.bookingStatus().name(),
                        OffsetDateTime.now(clock))
                == 0) {
            throw conflict(trackingRecord);
        }
    }

    /**
     * 主要実績の登録を保存する（Bolt 26b）。読み込んだときの版と同じときだけ現在状態と根拠の実績番号と確認中の理由（Bolt 39gc）と最新の到着見込みと最終取得時刻
     * （Bolt 39g3。当初の到着予定と経路版は書かない）と次の予定の実績の予定時刻（Bolt 39g4）と航海の到着予定と順の鍵の 4 列（Bolt 39g4b）と見込みの根拠の 2 列
     * （Bolt 39g4c。根拠の実績番号の実績も現在状態の根拠と同じく先に確かめる）を書いて版を 1 増やし、表にない
     * 実績番号の主要実績を追加する（実績は削除・上書きしない。T-INV-01）。表にある実績は中身が集約と同じでなければ、版を通さずに書いた経路の誤りとして
     * {@link IllegalStateException} にする（P-3。Bolt 39g2）。表で下書きの実績が集約で採用・確認中になっていれば、状態と採用者・採用時刻だけを書き換える（Bolt 39gb。確認中は Bolt 39gc）。
     * 版が違えば、下書きの行がもう下書きでなければ、同じ出典の実績が同時に登録されて一意制約 {@code uk_milestone_source} に違反したら、または根拠の実績番号の実績が
     * 表になければ（遅延の外部キーの違反がコミットのときに 500 になるのを先に拾う。P-5）、セーブポイントに戻して {@link ConcurrentTrackingRecordUpdateException}
     * にする（PostgreSQL は制約違反でトランザクションを中断するため。貨物予約の保存と同じ）。ほかの一意制約の違反（実績番号の重なりなど）は版の条件の後には起きない
     * はずの誤りなので、例外のまま上げる（P-6。前例は貨物予約の保存の制約の名前で分ける形）。
     */
    @Override
    @Transactional(propagation = Propagation.NESTED)
    public void update(TrackingRecord trackingRecord) {
        String trackingNumber = trackingRecord.trackingNumber().value();
        Integer statusBasisMilestoneNo = trackingRecord.statusBasisMilestoneNo().isPresent()
                ? trackingRecord.statusBasisMilestoneNo().getAsInt()
                : null;
        Integer latestEtaBasisMilestoneNo = basisMilestoneNo(trackingRecord);
        if (mapper.updateTrackingRecord(
                        trackingNumber,
                        trackingRecord.aggregateVersion(),
                        trackingRecord.currentStatus().name(),
                        statusBasisMilestoneNo,
                        trackingRecord.underReviewReason().map(Enum::name).orElse(null),
                        offset(trackingRecord.latestEta()),
                        basisKind(trackingRecord),
                        latestEtaBasisMilestoneNo,
                        trackingRecord
                                .lastAcquiredAt()
                                .map(MyBatisTrackingRecordRepository::offset)
                                .orElse(null),
                        offsetOrNull(trackingRecord.nextExpectedAt()),
                        voyageArrivalColumns(trackingRecord),
                        OffsetDateTime.now(clock))
                == 0) {
            throw conflict(trackingRecord);
        }
        try {
            saveMilestones(trackingRecord);
            saveDraftRevisions(trackingRecord);
            saveCorrections(trackingRecord);
        } catch (DuplicateKeyException e) {
            if (violates(e, SOURCE_UNIQUE_KEY)) {
                throw conflict(trackingRecord);
            }
            throw new IllegalStateException("主要実績の一意制約に違反した（実績番号の重なりなど）: " + trackingNumber, e);
        }
        if (statusBasisMilestoneNo != null && mapper.countMilestone(trackingNumber, statusBasisMilestoneNo) == 0) {
            throw conflict(trackingRecord);
        }
        // 見込みの根拠の実績番号も同じく先に確かめる（遅延の外部キー fk_tracking_record_latest_eta_basis。Bolt 39g4c）
        if (latestEtaBasisMilestoneNo != null
                && mapper.countMilestone(trackingNumber, latestEtaBasisMilestoneNo) == 0) {
            throw conflict(trackingRecord);
        }
    }

    /** 見込みの根拠の種類（根拠がなければ NULL。Bolt 39g4c）。 */
    private static String basisKind(TrackingRecord trackingRecord) {
        return trackingRecord
                .latestEstimateBasis()
                .map(basis -> basis.kind().name())
                .orElse(null);
    }

    /** 見込みの根拠の実績番号（根拠が実績でなければ NULL。Bolt 39g4c）。 */
    private static Integer basisMilestoneNo(TrackingRecord trackingRecord) {
        return trackingRecord
                .latestEstimateBasis()
                .filter(basis -> basis.milestoneNo().isPresent())
                .map(basis -> basis.milestoneNo().getAsInt())
                .orElse(null);
    }

    /** 2 列から見込みの根拠を組み立てる（種類が NULL なら Bolt 39g4c の前の行で根拠なし。2 列がそろうことは CHECK ck_tracking_record_latest_eta_basis が守る）。 */
    private static Optional<LatestEstimateBasis> latestEstimateBasisOf(TrackingRecordRow row) {
        return Optional.ofNullable(row.latestEtaBasis())
                .map(kind -> new LatestEstimateBasis(
                        LatestEstimateBasis.Kind.valueOf(kind),
                        row.latestEtaBasisMilestoneNo() == null
                                ? OptionalInt.empty()
                                : OptionalInt.of(row.latestEtaBasisMilestoneNo())));
    }

    /**
     * 表にない実績番号の実績を追加し、表で下書きの実績が集約で採用になっていれば書き換える。表の状態が集約と違い、書き換えられなければ競合。
     * 表にある実績は集約の実績と中身（種類・場所・発生時刻・出典・登録者・登録時刻・外部の出どころ）が同じでなければならず、表にあって集約にない実績も
     * あってはならない（P-3。Bolt 39g2）。版の条件を通った後にそれが崩れているのは、版を通さずに実績を書いた経路があるという誤りなので、黙って飛ばさずに
     * {@link IllegalStateException} でトランザクションを戻す（P-6 と同じく例外のまま上げる）。比べには読み込んでいる表の行を使い、照会は増やさない。
     */
    private void saveMilestones(TrackingRecord trackingRecord) {
        String trackingNumber = trackingRecord.trackingNumber().value();
        Map<Integer, MilestoneRow> savedRows = mapper.findMilestones(trackingNumber).stream()
                .collect(Collectors.toMap(MilestoneRow::milestoneNo, row -> row));
        // 表の行は原実績の値（ADR-026。効く値で比べると、訂正のある実績が「版を通さずに書いた」誤りになる）
        for (Milestone milestone : trackingRecord.recordedMilestones()) {
            MilestoneRow row = toRow(trackingNumber, milestone);
            MilestoneRow saved = savedRows.get(milestone.milestoneNo());
            if (saved == null) {
                mapper.insertMilestone(row);
                continue;
            }
            if (!sameContent(saved, row)) {
                throw new IllegalStateException(
                        "表の主要実績の中身が追跡記録と違う（版を通さずに書いた経路の誤り）: " + trackingNumber + " の実績 " + milestone.milestoneNo());
            }
            if (!sameState(saved, row) && !writeStateChange(milestone, saved, row)) {
                // 表の状態が集約と違う。下書きの採用でなければ、または表の行がもう下書きでなければ（別の採用が先に書いた）、競合
                throw conflict(trackingRecord);
            }
        }
        // 集約の実績番号は 1 からの連番なので、実績の数より大きい実績番号の行は集約にない。追加の後に見るので、同じ出典の同時の登録は先に
        // 一意制約の違反（競合）になる
        if (savedRows.keySet().stream()
                .anyMatch(milestoneNo ->
                        milestoneNo > trackingRecord.recordedMilestones().size())) {
            throw new IllegalStateException("表にあって追跡記録にない主要実績がある（版を通さずに書いた経路の誤り）: " + trackingNumber);
        }
    }

    /**
     * 状態の違いを書く。下書きの採用は状態と採用者・採用時刻を、訂正の承認の決め直し（Bolt 74。採用と確認中の間。採用の記録は同じ）は状態だけを
     * 書く。どちらでもないか、表の行がもうその状態でなければ偽（競合）。
     */
    private boolean writeStateChange(Milestone milestone, MilestoneRow saved, MilestoneRow row) {
        if (isRestatement(saved, row)) {
            return mapper.updateMilestoneRestatement(row) == 1;
        }
        return isAdoption(milestone) && mapper.updateMilestoneAdoption(row) == 1;
    }

    private static boolean isRestatement(MilestoneRow saved, MilestoneRow row) {
        return isJudged(saved.state())
                && isJudged(row.state())
                && Objects.equals(saved.adoptedBy(), row.adoptedBy())
                && sameInstant(saved.adoptedAt(), row.adoptedAt());
    }

    private static boolean isJudged(String state) {
        return MilestoneState.ADOPTED.name().equals(state)
                || MilestoneState.UNDER_REVIEW.name().equals(state);
    }

    /**
     * 表にない修正番号の下書きの修正を追加する（Bolt 75。修正は書き換えない）。表の修正が集約の先頭と違うのは、版を通さずに書いた経路の誤り。
     */
    private void saveDraftRevisions(TrackingRecord trackingRecord) {
        String trackingNumber = trackingRecord.trackingNumber().value();
        List<DraftRevision> saved = findDraftRevisions(trackingNumber);
        List<DraftRevision> revisions = trackingRecord.draftRevisions();
        if (saved.size() > revisions.size()
                || !revisions.subList(0, saved.size()).equals(saved)) {
            throw new IllegalStateException("表の下書きの修正が追跡記録と違う（版を通さずに書いた経路の誤り）: " + trackingNumber);
        }
        revisions
                .subList(saved.size(), revisions.size())
                .forEach(revision -> mapper.insertDraftRevision(toRow(trackingNumber, revision)));
    }

    private List<DraftRevision> findDraftRevisions(String trackingNumber) {
        return mapper.findDraftRevisions(trackingNumber).stream()
                .map(MyBatisTrackingRecordRepository::toDraftRevision)
                .toList();
    }

    private static DraftRevisionRow toRow(String trackingNumber, DraftRevision revision) {
        return new DraftRevisionRow(
                UUID.randomUUID(),
                trackingNumber,
                revision.revisionNo(),
                revision.milestoneNo(),
                revision.value().kind().name(),
                revision.value().location().unLocode(),
                offset(revision.value().occurredAt()),
                revision.revisedBy().value(),
                offset(revision.revisedAt()));
    }

    private static DraftRevision toDraftRevision(DraftRevisionRow row) {
        return new DraftRevision(
                row.revisionNo(),
                row.targetMilestoneNo(),
                new CorrectedMilestoneValue(
                        MilestoneKind.valueOf(row.newKind()),
                        new Location(row.newLocationUnlocode()),
                        utc(row.newOccurredAt())),
                new UserId(row.revisedBy()),
                utc(row.revisedAt()));
    }

    /**
     * 表にない訂正番号の訂正を追加し（Bolt 73）、承認待ちの行が集約で反映済みになっていれば判断を書く（Bolt 74）。ほかの違いと、表にあって集約に
     * ない訂正は、版を通さずに書いた経路の誤り。判断の行がもう承認待ちでなければ競合。
     */
    private void saveCorrections(TrackingRecord trackingRecord) {
        String trackingNumber = trackingRecord.trackingNumber().value();
        List<Correction> saved = findCorrections(trackingNumber);
        List<Correction> corrections = trackingRecord.corrections();
        if (saved.size() > corrections.size()) {
            throw correctionMismatch(trackingNumber);
        }
        for (int i = 0; i < saved.size(); i++) {
            Correction before = saved.get(i);
            Correction after = corrections.get(i);
            if (!before.equals(after)) {
                writeDecision(trackingRecord, before, after);
            }
        }
        corrections
                .subList(saved.size(), corrections.size())
                .forEach(correction -> mapper.insertCorrection(toRow(trackingNumber, correction)));
    }

    private void writeDecision(TrackingRecord trackingRecord, Correction before, Correction after) {
        String trackingNumber = trackingRecord.trackingNumber().value();
        // 判断で変わるのは状態と判断の記録（承認か却下）だけ
        if (!before.isPending() || !isDecisionOf(before, after)) {
            throw correctionMismatch(trackingNumber);
        }
        if (mapper.updateCorrectionDecision(toRow(trackingNumber, after)) == 0) {
            throw conflict(trackingRecord);
        }
    }

    private static boolean isDecisionOf(Correction before, Correction after) {
        if (after.dismissal() != null) {
            return before.dismissed(after.dismissal()).equals(after);
        }
        return after.approvedBy() != null
                && before.applied(after.approvedBy(), after.approvedAt()).equals(after);
    }

    private static IllegalStateException correctionMismatch(String trackingNumber) {
        return new IllegalStateException("表の訂正が追跡記録と違う（版を通さずに書いた経路の誤り）: " + trackingNumber);
    }

    private List<Correction> findCorrections(String trackingNumber) {
        return mapper.findCorrections(trackingNumber).stream()
                .map(MyBatisTrackingRecordRepository::toCorrection)
                .toList();
    }

    private static CorrectionRow toRow(String trackingNumber, Correction correction) {
        return new CorrectionRow(
                UUID.randomUUID(),
                trackingNumber,
                correction.correctionNo(),
                correction.milestoneNo(),
                correction.value().kind().name(),
                correction.value().location().unLocode(),
                offset(correction.value().occurredAt()),
                correction.reason(),
                correction.status().name(),
                correction.registeredBy().value(),
                offset(correction.registeredAt()),
                correction.approvedBy() == null ? null : correction.approvedBy().value(),
                correction.approvedAt() == null ? null : offset(correction.approvedAt()),
                correction.dismissal() == null
                        ? null
                        : correction.dismissal().dismissedBy().value(),
                correction.dismissal() == null
                        ? null
                        : offset(correction.dismissal().dismissedAt()),
                correction.dismissal() == null ? null : correction.dismissal().reason());
    }

    private static Correction toCorrection(CorrectionRow row) {
        return new Correction(
                row.correctionNo(),
                row.targetMilestoneNo(),
                new CorrectedMilestoneValue(
                        MilestoneKind.valueOf(row.newKind()),
                        new Location(row.newLocationUnlocode()),
                        utc(row.newOccurredAt())),
                row.reason(),
                CorrectionStatus.valueOf(row.status()),
                new UserId(row.registeredBy()),
                utc(row.registeredAt()),
                row.approvedBy() == null ? null : new UserId(row.approvedBy()),
                row.approvedAt() == null ? null : utc(row.approvedAt()),
                row.rejectedBy() == null
                        ? null
                        : new CorrectionDismissal(
                                new UserId(row.rejectedBy()), utc(row.rejectedAt()), row.rejectionReason()));
    }

    /** 表の行と集約の実績の中身が同じか（状態・採用者・採用時刻は {@link #sameState} が比べる。時刻は表の精度のマイクロ秒で比べる。P-3）。 */
    private static boolean sameContent(MilestoneRow saved, MilestoneRow row) {
        return saved.kind().equals(row.kind())
                && saved.locationUnlocode().equals(row.locationUnlocode())
                && sameInstant(saved.occurredAt(), row.occurredAt())
                && sameSourceAndRegistration(saved, row)
                && sameExternalOrigin(saved, row);
    }

    /** 出典（種類・参照・取得時刻）と登録者・登録時刻が同じか（P-3）。 */
    private static boolean sameSourceAndRegistration(MilestoneRow saved, MilestoneRow row) {
        return saved.sourceKind().equals(row.sourceKind())
                && saved.sourceRef().equals(row.sourceRef())
                && sameInstant(saved.acquiredAt(), row.acquiredAt())
                && saved.registeredBy().equals(row.registeredBy())
                && sameInstant(saved.registeredAt(), row.registeredAt());
    }

    /** 外部の出どころ（情報源 ID・外部 ID・公開した時刻）が同じか（P-3）。 */
    private static boolean sameExternalOrigin(MilestoneRow saved, MilestoneRow row) {
        return Objects.equals(saved.dataSourceId(), row.dataSourceId())
                && Objects.equals(saved.externalId(), row.externalId())
                && sameInstant(saved.publishedAt(), row.publishedAt());
    }

    private static boolean sameInstant(OffsetDateTime saved, OffsetDateTime row) {
        return Objects.equals(
                saved == null ? null : saved.toInstant().truncatedTo(ChronoUnit.MICROS),
                row == null ? null : row.toInstant().truncatedTo(ChronoUnit.MICROS));
    }

    /** 表の行と集約の実績の状態・採用者・採用時刻が同じか（同じなら書き換えない。採用時刻は瞬間で比べる）。 */
    private static boolean sameState(MilestoneRow saved, MilestoneRow row) {
        return saved.state().equals(row.state())
                && Objects.equals(saved.adoptedBy(), row.adoptedBy())
                && Objects.equals(
                        saved.adoptedAt() == null ? null : saved.adoptedAt().toInstant(),
                        row.adoptedAt() == null ? null : row.adoptedAt().toInstant());
    }

    /** 下書きの採用で書き換える実績か（外部原本の採用済み・確認中。採用者を持つ。確認中は Bolt 39gc）。 */
    private static boolean isAdoption(Milestone milestone) {
        return (milestone.state() == MilestoneState.ADOPTED || milestone.state() == MilestoneState.UNDER_REVIEW)
                && milestone.adoptedBy() != null;
    }

    private static ConcurrentTrackingRecordUpdateException conflict(TrackingRecord trackingRecord) {
        return new ConcurrentTrackingRecordUpdateException(
                trackingRecord.trackingNumber(), trackingRecord.aggregateVersion());
    }

    private static boolean violates(DuplicateKeyException e, String constraint) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.toLowerCase(Locale.ROOT).contains(constraint);
    }

    private static MilestoneRow toRow(String trackingNumber, Milestone milestone) {
        ExternalOrigin origin = milestone.externalOrigin();
        return new MilestoneRow(
                trackingNumber,
                milestone.milestoneNo(),
                milestone.kind().name(),
                milestone.location().unLocode(),
                offset(milestone.occurredAt()),
                milestone.source().kind().name(),
                milestone.source().reference(),
                offset(milestone.source().acquiredAt()),
                milestone.state().name(),
                milestone.registeredBy().value(),
                offset(milestone.registeredAt()),
                origin == null ? null : origin.dataSourceId(),
                origin == null ? null : origin.externalId(),
                origin == null ? null : offset(origin.publishedAt()),
                milestone.adoptedBy() == null ? null : milestone.adoptedBy().value(),
                milestone.adoptedAt() == null ? null : offset(milestone.adoptedAt()));
    }

    private static Milestone toMilestone(MilestoneRow row) {
        ExternalOrigin origin = row.dataSourceId() == null
                ? null
                : new ExternalOrigin(row.dataSourceId(), row.externalId(), utc(row.publishedAt()));
        return new Milestone(
                row.milestoneNo(),
                MilestoneKind.valueOf(row.kind()),
                new Location(row.locationUnlocode()),
                utc(row.occurredAt()),
                new Source(SourceKind.valueOf(row.sourceKind()), row.sourceRef(), utc(row.acquiredAt())),
                MilestoneState.valueOf(row.state()),
                new UserId(row.registeredBy()),
                utc(row.registeredAt()),
                origin,
                row.adoptedBy() == null ? null : new UserId(row.adoptedBy()),
                row.adoptedAt() == null ? null : utc(row.adoptedAt()));
    }

    @Override
    public Optional<TrackingRecord> findByBookingId(UUID bookingId) {
        return mapper.findTrackingRecordByBookingId(bookingId).map(this::toRecord);
    }

    private TrackingRecord toRecord(TrackingRecordRow row) {
        // 経路版と到着予定の 4 列は表で NOT NULL（Bolt 26c）
        List<ScheduledLeg> legs = mapper.findScheduledLegs(row.trackingNumber()).stream()
                .map(leg -> new ScheduledLeg(
                        leg.voyageNumber(),
                        new Location(leg.loadUnlocode()),
                        new Location(leg.dischargeUnlocode()),
                        utc(leg.departureAt()),
                        utc(leg.arrivalAt())))
                .toList();
        return TrackingRecord.reconstitute(
                new TrackingNumber(row.trackingNumber()),
                row.bookingId(),
                new CompanyId(row.shipperCompanyId()),
                new CompanyId(row.consigneeCompanyId()),
                TrackedBookingStatus.valueOf(row.bookingStatus()),
                new Schedule(row.routingCaseNumber(), row.routeVersionNo(), legs),
                TrackingStatus.valueOf(row.currentStatus()),
                row.statusBasisMilestoneNo() == null
                        ? OptionalInt.empty()
                        : OptionalInt.of(row.statusBasisMilestoneNo()),
                Optional.ofNullable(row.underReviewReason()).map(UnderReviewReason::valueOf),
                new MilestoneLog(
                        mapper.findMilestones(row.trackingNumber()).stream()
                                .map(MyBatisTrackingRecordRepository::toMilestone)
                                .toList(),
                        findDraftRevisions(row.trackingNumber()),
                        findCorrections(row.trackingNumber())),
                utc(row.originalEta()),
                utc(row.latestEta()),
                latestEstimateBasisOf(row),
                Optional.ofNullable(row.lastAcquiredAt()).map(MyBatisTrackingRecordRepository::utc),
                Optional.ofNullable(row.nextExpectedAt()).map(MyBatisTrackingRecordRepository::utc),
                voyageArrivalOf(row),
                utc(row.createdAt()),
                row.version());
    }

    /** 航海の到着予定と順の鍵の 4 列の値（受けていなければ 4 つとも null。Bolt 39g4b）。 */
    private static TrackingRecordMapper.VoyageArrivalColumns voyageArrivalColumns(TrackingRecord trackingRecord) {
        return trackingRecord
                .voyageArrival()
                .map(arrival -> new TrackingRecordMapper.VoyageArrivalColumns(
                        offsetOrNull(arrival.arrivalAt()),
                        offset(arrival.order().publishedAt()),
                        offset(arrival.order().acquiredAt()),
                        arrival.order().sourceReference()))
                .orElseGet(() -> new TrackingRecordMapper.VoyageArrivalColumns(null, null, null, null));
    }

    /** 4 列から航海の到着予定を組み立てる（順の鍵が NULL なら受けていない。順の鍵がそろうことは CHECK ck_tracking_record_voyage_arrival が守る）。 */
    private static Optional<VoyageArrival> voyageArrivalOf(TrackingRecordRow row) {
        if (row.voyageArrivalPublishedAt() == null) {
            return Optional.empty();
        }
        return Optional.of(new VoyageArrival(
                Optional.ofNullable(row.voyageArrivalAt()).map(MyBatisTrackingRecordRepository::utc),
                new PublicationOrder(
                        utc(row.voyageArrivalPublishedAt()),
                        utc(row.voyageArrivalAcquiredAt()),
                        row.voyageArrivalSourceRef())));
    }

    @Override
    public List<TrackingNumber> findTrackingNumbersByFinalLegVoyage(String voyageNumber) {
        return mapper.findTrackingNumbersByFinalLegVoyage(voyageNumber).stream()
                .map(TrackingNumber::new)
                .toList();
    }

    private static OffsetDateTime offset(UtcInstant instant) {
        return instant.instant().atOffset(ZoneOffset.UTC);
    }

    /** 空なら NULL（NULL 可の日時の列。Bolt 39g4）。 */
    private static OffsetDateTime offsetOrNull(Optional<UtcInstant> instant) {
        return instant.map(MyBatisTrackingRecordRepository::offset).orElse(null);
    }

    private static UtcInstant utc(OffsetDateTime value) {
        return new UtcInstant(value.toInstant());
    }

    @Override
    public Optional<TrackingRecord> findByTrackingNumber(TrackingNumber trackingNumber) {
        return mapper.findTrackingRecordByTrackingNumber(trackingNumber.value()).map(this::toRecord);
    }

    /** 追跡番号の行を押さえてから組み立てる（押さえる前に読んだ値をキャッシュから使わない。Bolt 39g の決定 (4)）。 */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<TrackingRecord> findByTrackingNumberForUpdate(TrackingNumber trackingNumber) {
        if (mapper.lockByTrackingNumber(trackingNumber.value()) == null) {
            return Optional.empty();
        }
        return findByTrackingNumber(trackingNumber);
    }

    /** 案件番号の追跡記録を、行を押さえずに読む（Bolt 85）。 */
    @Override
    public Optional<TrackingRecord> findByRoutingCaseNumber(String routingCaseNumber) {
        return mapper.findTrackingNumbersByRoutingCaseNumber(routingCaseNumber).stream()
                .findFirst()
                .flatMap(number -> findByTrackingNumber(new TrackingNumber(number)));
    }

    /** 案件番号の追跡記録の行を押さえてから組み立てる（Bolt 84-3。前例 {@link #findByTrackingNumberForUpdate}）。 */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<TrackingRecord> findByRoutingCaseNumberForUpdate(String routingCaseNumber) {
        return mapper.lockByRoutingCaseNumber(routingCaseNumber).stream()
                .findFirst()
                .flatMap(number -> findByTrackingNumber(new TrackingNumber(number)));
    }

    /** 予定を新しい経路版に置き換えて保存する（Bolt 84-3）。予定の区間は全部消して入れ直す（実績からの参照はない）。版が違えば競合。 */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveScheduleReassignment(TrackingRecord trackingRecord) {
        String trackingNumber = trackingRecord.trackingNumber().value();
        Schedule schedule = trackingRecord.schedule();
        if (mapper.updateTrackingSchedule(
                        trackingNumber,
                        trackingRecord.aggregateVersion(),
                        schedule.routeVersionNo(),
                        offset(trackingRecord.originalEta()),
                        offset(trackingRecord.latestEta()),
                        basisKind(trackingRecord),
                        basisMilestoneNo(trackingRecord),
                        trackingRecord
                                .lastAcquiredAt()
                                .map(MyBatisTrackingRecordRepository::offset)
                                .orElse(null),
                        offsetOrNull(trackingRecord.nextExpectedAt()),
                        voyageArrivalColumns(trackingRecord),
                        OffsetDateTime.now(clock))
                == 0) {
            throw conflict(trackingRecord);
        }
        mapper.deleteScheduledLegs(trackingNumber);
        List<ScheduledLeg> legs = schedule.legs();
        for (int i = 0; i < legs.size(); i++) {
            ScheduledLeg leg = legs.get(i);
            mapper.insertScheduledLeg(new ScheduledLegRow(
                    trackingNumber,
                    i + 1,
                    leg.voyageNumber(),
                    leg.load().unLocode(),
                    leg.discharge().unLocode(),
                    offset(leg.departureAt()),
                    offset(leg.arrivalAt())));
        }
    }

    @Override
    public Optional<TrackingRecord> findByTrackingNumber(TrackingNumber trackingNumber, CompanyId shipperCompanyId) {
        return mapper.findTrackingRecordByTrackingNumberAndShipper(trackingNumber.value(), shipperCompanyId.value())
                .map(this::toRecord);
    }

    @Override
    public List<TrackingRecordSummary> findRecentSummariesByShipper(CompanyId shipperCompanyId, int limit) {
        return mapper.findRecentSummariesByShipper(shipperCompanyId.value(), limit).stream()
                .map(MyBatisTrackingRecordRepository::toSummary)
                .toList();
    }

    @Override
    public List<TrackingRecordSummary> findRecentSummaries(Set<CompanyId> shipperCompanyIds, int limit) {
        if (shipperCompanyIds.isEmpty()) {
            // IN () は書けない。判定の部品も空の集合では呼ばない（Bolt 38g。38f2 の前例）
            return List.of();
        }
        List<UUID> ids = shipperCompanyIds.stream().map(CompanyId::value).toList();
        return mapper.findRecentSummaries(ids, limit).stream()
                .map(MyBatisTrackingRecordRepository::toSummary)
                .toList();
    }

    private static TrackingRecordSummary toSummary(TrackingRecordSummaryRow row) {
        return new TrackingRecordSummary(
                new TrackingNumber(row.trackingNumber()),
                TrackingStatus.valueOf(row.currentStatus()),
                utc(row.originalEta()),
                utc(row.latestEta()),
                Optional.ofNullable(row.lastAcquiredAt()).map(MyBatisTrackingRecordRepository::utc),
                Optional.ofNullable(row.nextExpectedAt()).map(MyBatisTrackingRecordRepository::utc),
                utc(row.createdAt()),
                TrackedBookingStatus.valueOf(row.bookingStatus()) == TrackedBookingStatus.CANCELLED,
                row.correctionPending());
    }
}
