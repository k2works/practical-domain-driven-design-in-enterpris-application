package com.example.cargotracker.tracking.interfaces.web;

import com.example.cargotracker.platform.web.DateTimeDisplay;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.application.internal.queryservices.RecentTrackingRecords;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordDetail;
import com.example.cargotracker.tracking.domain.model.aggregates.MilestoneAdoption;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.AdoptionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.CustomerMilestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CustomerTrackingView;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevisionRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import com.example.cargotracker.tracking.domain.model.valueobjects.Schedule;
import com.example.cargotracker.tracking.domain.model.valueobjects.SchedulePoint;
import com.example.cargotracker.tracking.domain.model.valueobjects.ScheduledLeg;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackedBookingStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingStatus;
import java.time.Duration;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.IntStream;

/** S-11・S-12・S-13 の表示の値（社内の画面の日時は利用者のタイムゾーンと UTC を併記する。Bolt 22・26・26c）。 */
public final class TrackingRecordViews {

    /**
     * 追跡状態の表示名（ドメインモデルの追跡状態の候補の名前。業務責任者の確認前。Bolt 26 計画の確認ポイント 6）。荷主の照会（US-09）も
     * 同じ名前を使う。10 個の値を表に置く（switch では循環的複雑度の上限を超えるため）。表にない値は例外にし、すべての値に表示名があることを画面の単体テストで
     * 確かめる（値を足したときの抜けを拾う。Bolt 26 レビュー P-1）。
     */
    private static final Map<TrackingStatus, String> STATUS_NAMES = new EnumMap<>(Map.of(
            TrackingStatus.BOOKED, "予約確定",
            TrackingStatus.PICKUP_SCHEDULED, "集荷予定",
            TrackingStatus.PICKED_UP, "集荷済み",
            TrackingStatus.RECEIVED_AT_ORIGIN, "出発地搬入済み",
            TrackingStatus.IN_TRANSIT, "輸送中",
            TrackingStatus.TRANSSHIPPING, "積替え中",
            TrackingStatus.ARRIVED_AT_DESTINATION, "目的地到着",
            TrackingStatus.READY_FOR_DELIVERY, "引渡し可能",
            TrackingStatus.DELIVERED, "引渡し済み",
            TrackingStatus.UNDER_REVIEW, "確認中"));

    /** 実績の種類の表示名（用語集の実績の種類。Bolt 26c）。 */
    private static final Map<MilestoneKind, String> KIND_NAMES = new EnumMap<>(Map.of(
            MilestoneKind.PICKUP, "集荷",
            MilestoneKind.RECEIPT_AT_ORIGIN, "搬入",
            MilestoneKind.DEPARTURE, "出発",
            MilestoneKind.TRANSSHIPMENT, "積替",
            MilestoneKind.ARRIVAL, "到着",
            MilestoneKind.DELIVERY, "引渡し"));

    /** 出典の種類の表示名（用語集の出典の種類。Bolt 26c）。 */
    private static final Map<SourceKind, String> SOURCE_KIND_NAMES = new EnumMap<>(Map.of(
            SourceKind.EXTERNAL_RECORD, "外部原本",
            SourceKind.FIELD_RECORD, "現場記録",
            SourceKind.INTERNAL_CHECK, "社内確認",
            SourceKind.MANUAL_ENTRY, "手動入力"));

    /** 実績の状態の表示名（用語集の実績の状態。Bolt 26c）。 */
    private static final Map<MilestoneState, String> MILESTONE_STATE_NAMES = new EnumMap<>(Map.of(
            MilestoneState.DRAFT, "下書き",
            MilestoneState.ADOPTED, "採用",
            MilestoneState.UNDER_REVIEW, "確認中",
            MilestoneState.RETAINED_ONLY, "保持のみ"));

    private TrackingRecordViews() {}

    static Optional<TrackingNumber> parseTrackingNumber(String text) {
        try {
            return Optional.of(new TrackingNumber(text));
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }

    private static String shownStatus(TrackingStatus status, boolean cancelled) {
        return cancelled ? CANCELLED : status(status);
    }

    /** 追跡状態の表示名。荷受人に見せる追跡の項目の公開 API も使う（W14 の Bolt 91）。 */
    public static String status(TrackingStatus status) {
        return name(STATUS_NAMES, status, "追跡状態");
    }

    /** 実績の種類の表示名。荷受人に見せる追跡の項目の公開 API も使う（W14 の Bolt 91）。 */
    public static String kind(MilestoneKind kind) {
        return name(KIND_NAMES, kind, "実績の種類");
    }

    static String sourceKind(SourceKind sourceKind) {
        return name(SOURCE_KIND_NAMES, sourceKind, "出典の種類");
    }

    static String milestoneState(MilestoneState state) {
        return name(MILESTONE_STATE_NAMES, state, "実績の状態");
    }

    /** 表にない値は例外にする（値を足したときの抜けを画面の単体テストで拾う）。 */
    private static <E extends Enum<E>> String name(Map<E, String> names, E value, String what) {
        String name = names.get(value);
        if (name == null) {
            throw new IllegalStateException(what + "の表示名がありません: " + value);
        }
        return name;
    }

    /**
     * S-11 の 1 行。
     *
     * @param trackingNumber 追跡番号
     * @param status 現在状態の表示名
     * @param originalEta 当初の到着予定
     * @param latestEta 最新の到着見込み（Bolt 39g3。U-3）
     * @param lastAcquiredAt 最終取得時刻（なければ「なし」。Bolt 39g3）
     * @param startedAt 追跡の開始時刻
     * @param underReview 現在状態が確認中か（状態バッジで示す。Bolt 39gc）
     * @param freshnessExceeded 照会したときに鮮度超過か（現在状態のセルに鮮度超過の印を並べる。Bolt 39g4）
     */
    record Row(
            String trackingNumber,
            String status,
            String originalEta,
            String latestEta,
            String lastAcquiredAt,
            String startedAt,
            boolean underReview,
            boolean freshnessExceeded,
            boolean correctionPending) {}

    /** 予約が取り消された追跡の、現在の状態の代わりの語。追跡の状態の導き方と保存する値は変えない（表示だけ。Bolt 66-1）。 */
    static final String CANCELLED = "取消済み";

    /** S-11 の最終取得時刻のないセルの文（本計画 CP-5。Bolt 39g3）。 */
    static final String NO_LAST_ACQUIRED_IN_LIST = "なし";

    /** S-12・C-10 の照会の結果の最終取得時刻がないときの文（本計画 CP-5。Bolt 39g3）。 */
    static final String NO_LAST_ACQUIRED_YET = "まだありません";

    static List<Row> list(RecentTrackingRecords recent) {
        return recent.rows().stream()
                .map(summary -> new Row(
                        summary.trackingNumber().value(),
                        shownStatus(summary.currentStatus(), summary.cancelled()),
                        staff(summary.originalEta()),
                        staff(summary.latestEta()),
                        summary.lastAcquiredAt().map(TrackingRecordViews::staff).orElse(NO_LAST_ACQUIRED_IN_LIST),
                        staff(summary.startedAt()),
                        !summary.cancelled() && summary.currentStatus() == TrackingStatus.UNDER_REVIEW,
                        !summary.cancelled() && recent.freshnessExceeded(summary),
                        summary.correctionPending()))
                .toList();
    }

    /** S-12 の次の予定の実績がないときの文（本計画 CP-4。Bolt 39g4）。 */
    static final String NO_NEXT_EXPECTED = "なし";

    /**
     * S-12 の鮮度超過の警告の文（本計画 CP-4、D-135。Bolt 39g4）。時間は判定の許容範囲から作る（直書きしない。前例 Bolt 33c のロックの方針の値）。
     *
     * @param tolerance 鮮度の判定の許容範囲
     */
    static String freshnessWarning(Duration tolerance) {
        return "次の予定の実績が予定時刻から " + tolerance.toHours() + " 時間を過ぎても届いていません。";
    }

    /**
     * S-12 の表示。
     *
     * @param trackingNumber 追跡番号
     * @param status 現在状態の表示名
     * @param originalEta 当初の到着予定
     * @param latestEta 最新の到着見込み
     * @param latestEstimateBasis 見込みの根拠の文（根拠がなければ「記録がありません」。Bolt 39g4c）
     * @param lastAcquiredAt 最終取得時刻（なければ「まだありません」。Bolt 39g3）
     * @param nextExpectedAt 次の予定の実績の予定時刻（なければ「なし」。Bolt 39g4）
     * @param freshnessWarning 鮮度超過の警告の文（鮮度超過でなければ {@code null}。Bolt 39g4）
     * @param route 予定の経路版（案件番号と経路版）
     * @param legs 予定区間（区間の順）
     * @param milestones 主要実績（発生時刻の順。同じ時刻は実績番号の順。Bolt 26c）
     * @param version 追跡記録の版（下書きの採用の隠し項目。競合の検出。Bolt 39gb）
     * @param underReview 現在状態が確認中か（状態バッジで示す。Bolt 39gc）
     * @param underReviewNote 確認中の理由の文（確認中でなければ {@code null}。Bolt 39gc）
     */
    @SuppressWarnings("java:S107") // 画面の 1 つの表示の値をそのまま持つ
    record DetailView(
            String trackingNumber,
            String status,
            String originalEta,
            String latestEta,
            String latestEstimateBasis,
            String lastAcquiredAt,
            String nextExpectedAt,
            String freshnessWarning,
            String route,
            List<LegView> legs,
            List<MilestoneView> milestones,
            long version,
            boolean underReview,
            String underReviewNote) {}

    /**
     * 予定区間の 1 項目。
     *
     * @param summary 航海・積地から揚地（社内の S-12 は先頭に「区間 n、」を付ける。荷主の C-10 は付けない。Bolt 37f3）
     * @param departureAt 出発予定
     * @param arrivalAt 到着予定
     */
    record LegView(String summary, String departureAt, String arrivalAt) {}

    /**
     * 主要実績の 1 項目（Bolt 26c）。
     *
     * @param anchor 項目の id（既存の実績へのリンクの行き先。{@code milestone-1}）
     * @param summary 実績番号・種類・場所
     * @param occurredAt 発生時刻
     * @param source 出典（種類・参照・取得時刻）
     * @param state 状態の表示名
     * @param milestoneNo 実績番号（採用の送り先）
     * @param adoptable 採用のボタンを出すか（候補で採用できる下書き。Bolt 39gb）
     * @param adoptionNote 採用の欄の文（置き換えられた下書き・採用できない理由。なければ {@code null}。Bolt 39gb）
     */
    record MilestoneView(
            String anchor,
            String summary,
            String occurredAt,
            String source,
            String state,
            int milestoneNo,
            boolean adoptable,
            String adoptionNote,
            String customerDisplay,
            boolean correctable,
            CorrectionView pendingCorrection,
            List<AppliedCorrectionView> appliedCorrections,
            String recordedValue,
            List<DismissedCorrectionView> dismissedCorrections,
            boolean revisable,
            DraftRevisionView draftRevision) {}

    /**
     * 直した下書きの記録（採用の後も示す。Bolt 75）。
     *
     * @param ingestedValue 取り込んだ値
     * @param revisedAt 直した時刻の列（修正の順）
     */
    record DraftRevisionView(String ingestedValue, List<String> revisedAt) {}

    /**
     * 実績の下に残す却下した訂正（Bolt 74-1）。
     *
     * @param summary 訂正番号・訂正の種類と場所・発生時刻
     * @param reason 訂正の理由
     * @param dismissalReason 却下の理由
     * @param dismissedAt 却下の時刻
     */
    record DismissedCorrectionView(String summary, String reason, String dismissalReason, String dismissedAt) {}

    /**
     * 実績の下に示す反映済みの訂正（Bolt 74）。
     *
     * @param summary 訂正番号・訂正の種類と場所・発生時刻
     * @param reason 理由
     * @param approvedAt 承認の時刻
     */
    record AppliedCorrectionView(String summary, String reason, String approvedAt) {}

    /**
     * 訂正の承認の画面の対象と変更内容（Bolt 74）。
     *
     * @param trackingNumber 追跡番号
     * @param correctionNo 訂正番号
     * @param milestoneNo 対象の実績番号
     * @param registrant 登録した人（本人かどうか）
     * @param currentStatus 現在状態
     * @param current 今の値
     * @param corrected 訂正の値
     * @param reason 理由
     * @param registeredAt 登録の時刻
     * @param pending 承認待ちか
     * @param version 追跡記録の版
     */
    record ApprovalView(
            String trackingNumber,
            int correctionNo,
            int milestoneNo,
            String registrant,
            String currentStatus,
            CorrectionValueView current,
            CorrectionValueView corrected,
            String reason,
            String registeredAt,
            boolean pending,
            long version) {}

    static ApprovalView approval(TrackingRecord trackingRecord, Correction correction, boolean own) {
        return new ApprovalView(
                trackingRecord.trackingNumber().value(),
                correction.correctionNo(),
                correction.milestoneNo(),
                own ? "あなたが登録した訂正" : "ほかの追跡管理者が登録した訂正",
                status(trackingRecord.currentStatus()),
                correctionValue(trackingRecord.milestones().get(correction.milestoneNo() - 1)),
                correctionValue(correction.value()),
                correction.reason(),
                staff(correction.registeredAt()),
                correction.isPending(),
                trackingRecord.aggregateVersion());
    }

    private static List<AppliedCorrectionView> appliedCorrections(TrackingRecord trackingRecord, int milestoneNo) {
        return trackingRecord.corrections().stream()
                .filter(correction ->
                        correction.milestoneNo() == milestoneNo && correction.status() == CorrectionStatus.APPLIED)
                .map(correction -> new AppliedCorrectionView(
                        "訂正 " + correction.correctionNo() + "（反映済み）: "
                                + kind(correction.value().kind()) + "、"
                                + correction.value().location().unLocode() + "、発生 "
                                + staff(correction.value().occurredAt()),
                        correction.reason(),
                        staff(correction.approvedAt())))
                .toList();
    }

    private static List<DismissedCorrectionView> dismissedCorrections(TrackingRecord trackingRecord, int milestoneNo) {
        return trackingRecord.corrections().stream()
                .filter(correction ->
                        correction.milestoneNo() == milestoneNo && correction.status() == CorrectionStatus.REJECTED)
                .map(correction -> new DismissedCorrectionView(
                        "訂正 " + correction.correctionNo() + "（却下）: "
                                + kind(correction.value().kind()) + "、"
                                + correction.value().location().unLocode() + "、発生 "
                                + staff(correction.value().occurredAt()),
                        correction.reason(),
                        correction.dismissal().reason(),
                        staff(correction.dismissal().dismissedAt())))
                .toList();
    }

    /** 反映済みの訂正がある実績の訂正前の値（訂正を重ねる前の値。下書きを直していれば直した値。なければ {@code null}）。 */
    private static String recordedValue(TrackingRecord trackingRecord, int milestoneNo) {
        if (appliedCorrections(trackingRecord, milestoneNo).isEmpty()) {
            return null;
        }
        return "訂正前の値 " + plainValue(trackingRecord.uncorrectedMilestone(milestoneNo));
    }

    /**
     * 実績の下に示す承認待ちの訂正（Bolt 73）。
     *
     * @param summary 訂正番号・訂正の種類と場所
     * @param occurredAt 訂正の発生時刻
     * @param reason 理由
     * @param registeredAt 登録の時刻
     */
    record CorrectionView(int correctionNo, String summary, String occurredAt, String reason, String registeredAt) {}

    /**
     * 訂正の画面に並べる値（今の値と訂正の値。Bolt 73）。
     *
     * @param kind 種類
     * @param location 場所
     * @param occurredAt 発生時刻
     */
    record CorrectionValueView(String kind, String location, String occurredAt) {}

    static CorrectionValueView correctionValue(Milestone milestone) {
        return new CorrectionValueView(
                kind(milestone.kind()), milestone.location().unLocode(), staff(milestone.occurredAt()));
    }

    static CorrectionValueView correctionValue(CorrectedMilestoneValue value) {
        return new CorrectionValueView(kind(value.kind()), value.location().unLocode(), staff(value.occurredAt()));
    }

    /** 実績を訂正できない理由の文（Bolt 73）。入力の誤りの理由は画面が項目の下に示すので、ここには来ない。 */
    static String correctionBlocker(CorrectionRejectionReason reason) {
        return switch (reason) {
            case BOOKING_CANCELLED -> "取消済みの予約の実績は訂正できません。";
            case NOT_CORRECTABLE_STATE -> "訂正できるのは採用か確認中の実績だけです。";
            case PENDING_EXISTS -> "承認待ちの訂正があります。";
            case MILESTONE_NOT_FOUND, REASON_REQUIRED, REASON_TOO_LONG, UNCHANGED, OCCURRED_IN_FUTURE ->
                throw new IllegalStateException("訂正できない理由として示さない: " + reason);
        };
    }

    private static CorrectionView pendingCorrection(TrackingRecord trackingRecord, int milestoneNo) {
        return trackingRecord.corrections().stream()
                .filter(correction -> correction.milestoneNo() == milestoneNo && correction.isPending())
                .findFirst()
                .map(correction -> new CorrectionView(
                        correction.correctionNo(),
                        "訂正 " + correction.correctionNo() + "（承認待ち）: "
                                + kind(correction.value().kind()) + "、"
                                + correction.value().location().unLocode(),
                        staff(correction.value().occurredAt()),
                        correction.reason(),
                        staff(correction.registeredAt())))
                .orElse(null);
    }

    /** 顧客に表示する実績の文（採用済みの実績だけが顧客の C-10 に出る。Bolt 40-10。US-11 AC1）。 */
    static final String SHOWN_TO_CUSTOMER = "表示する";

    /** 顧客に表示しない実績の文（下書き・確認中は社内の確認状態。Bolt 40-10）。 */
    static final String NOT_SHOWN_TO_CUSTOMER = "表示しない（社内の確認状態）";

    /** 置き換えられた下書きの文（Bolt 39gb の行 43。行 10・11 で「新しい原本」は偽になるのでこの文にする）。 */
    static final String SUPERSEDED = "後から公開された原本に置き換えられました";

    /** 採用済みと同じ値の候補の文（Bolt 39gb の行 53）。 */
    static final String SAME_AS_ADOPTED = "採用済みの実績と同じ値です";

    /** 確認中の実績と同じ値の候補の文（Bolt 39gc の行 14）。 */
    static final String SAME_AS_UNDER_REVIEW = "確認中の実績と同じ値です";

    /** 確認中の実績と値が違う候補の文（Bolt 39gc の行 13）。 */
    static final String CONFLICTS_WITH_UNDER_REVIEW = "確認中の実績と値が違います";

    /** 採用すると確認中になる候補の注記（Bolt 39gc の行 15。本計画 CP-7）。 */
    static final String ADOPTION_PLACES_UNDER_REVIEW = "採用すると、時系列に反するため確認中になります";

    /**
     * 採用の拒否の理由の文（Bolt 39gb。画面の欄と POST の結果で同じ文を使う）。判断済みの実績が確認中なら、値の違いの文を確認中の文にする（Bolt 39gc）。
     *
     * @param reason 理由
     * @param decidedState 値の違う判断済みの実績の状態（なければ空）
     */
    static String adoptionRejection(AdoptionRejectionReason reason, Optional<MilestoneState> decidedState) {
        if (reason == AdoptionRejectionReason.CONFLICTS_WITH_ADOPTED
                && decidedState.filter(MilestoneState.UNDER_REVIEW::equals).isPresent()) {
            return CONFLICTS_WITH_UNDER_REVIEW;
        }
        return adoptionRejection(reason);
    }

    /** 採用の拒否の理由の文（Bolt 39gb。画面の欄と POST の結果で同じ文を使う）。 */
    static String adoptionRejection(AdoptionRejectionReason reason) {
        return switch (reason) {
            case NOT_CANDIDATE -> "候補ではありません";
            case CONFLICTS_WITH_ADOPTED -> "採用済みの実績と値が違います";
            case BOOKING_CANCELLED -> "取消済みの予約の実績は採用できません";
            case TRACKING_COMPLETED -> "完了した追跡の実績は採用できません";
            case OCCURRED_IN_FUTURE -> "発生時刻がいまより後の実績は採用できません";
        };
    }

    /**
     * S-12 の表示。下書きの採用の欄は、閲覧者が今採用したらどうなるかを同じドメインの操作（{@link TrackingRecord#adoptCandidate}。純粋）で試して決める
     * （ボタンと POST の判定をずらさない。Bolt 39gb）。
     *
     * @param found 追跡記録と照会したときの鮮度の判定（Bolt 39g4。判定は照会サービスが行い、ここでは示すだけ）
     * @param viewer 閲覧者（採用者になる追跡管理者）
     * @param now 今の時刻（未来の発生時刻の判定）
     */
    static DetailView detail(TrackingRecordDetail found, UserId viewer, UtcInstant now) {
        TrackingRecord trackingRecord = found.trackingRecord();
        Schedule schedule = trackingRecord.schedule();
        boolean cancelled = trackingRecord.bookingStatus() == TrackedBookingStatus.CANCELLED;
        return new DetailView(
                trackingRecord.trackingNumber().value(),
                shownStatus(trackingRecord.currentStatus(), cancelled),
                staff(trackingRecord.originalEta()),
                staff(trackingRecord.latestEta()),
                latestEstimateBasis(trackingRecord),
                trackingRecord.lastAcquiredAt().map(TrackingRecordViews::staff).orElse(NO_LAST_ACQUIRED_YET),
                trackingRecord.nextExpectedAt().map(TrackingRecordViews::staff).orElse(NO_NEXT_EXPECTED),
                found.freshnessExceeded() && !cancelled ? freshnessWarning(found.freshnessTolerance()) : null,
                schedule.routingCaseNumber() + " 版 " + schedule.routeVersionNo(),
                legs(schedule.legs(), TrackingRecordViews::staff, TrackingRecordViews::legSummary),
                trackingRecord.milestones().stream()
                        .sorted(Comparator.comparing((Milestone milestone) ->
                                        milestone.occurredAt().instant())
                                .thenComparingInt(Milestone::milestoneNo))
                        .map(milestone -> milestone(trackingRecord, milestone, viewer, now))
                        .toList(),
                trackingRecord.aggregateVersion(),
                !cancelled && trackingRecord.currentStatus() == TrackingStatus.UNDER_REVIEW,
                underReviewNote(trackingRecord));
    }

    /** S-12 の見込みの根拠のない行（Bolt 39g4c の前に見込みを決めた追跡記録）の文（【業務の判断】(ax)、台帳 D-140）。 */
    static final String NO_LATEST_ESTIMATE_BASIS = "記録がありません";

    /**
     * S-12 の見込みの根拠の文（Bolt 39g4c の行 6。【業務の判断】(aw)・(ax)、計画 決定 (5)）。区間は根拠の実績を結んだ予定の時点、時間は集約の見込みの遅れ
     * （最新の到着見込み − 当初の到着予定）を書式にするだけで、規則の加算の形を写さない。航海の到着予定は最後の区間の航海番号と取得時刻。
     */
    private static String latestEstimateBasis(TrackingRecord trackingRecord) {
        return trackingRecord
                .latestEstimateBasis()
                .map(basis -> switch (basis.kind()) {
                    case ORIGINAL_ETA -> "当初の到着予定";
                    case MILESTONE ->
                        milestoneBasis(trackingRecord, basis.milestoneNo().getAsInt());
                    case VOYAGE_ARRIVAL ->
                        "航海 " + trackingRecord.schedule().legs().getLast().voyageNumber() + " の到着予定（取得 "
                                + staff(trackingRecord
                                        .voyageArrival()
                                        .orElseThrow()
                                        .order()
                                        .acquiredAt())
                                + "）";
                })
                .orElse(NO_LATEST_ESTIMATE_BASIS);
    }

    private static String milestoneBasis(TrackingRecord trackingRecord, int milestoneNo) {
        Milestone milestone = trackingRecord.milestones().get(milestoneNo - 1);
        String place = "実績 " + milestoneNo + "、" + milestone.location().unLocode();
        if (milestone.kind() == MilestoneKind.ARRIVAL) {
            return "到着の実績（" + place + "）";
        }
        SchedulePoint point = trackingRecord.latestEstimateBasisPoint().orElseThrow();
        return "区間 " + (point.legIndex() + 1) + " の" + kind(milestone.kind()) + "の実績（" + place + "、"
                + delayFromOriginal(trackingRecord.latestEstimateDelay()) + "）";
    }

    /** 当初からの見込みの遅れの書式（時間と分。分未満は切り捨て。0 分は「当初の到着予定どおり」）。 */
    private static String delayFromOriginal(Duration delay) {
        long minutes = delay.toMinutes();
        if (minutes <= 0) {
            return "当初の到着予定どおり";
        }
        long hours = minutes / 60;
        long rest = minutes % 60;
        if (hours == 0) {
            return "当初より " + rest + " 分遅れ";
        }
        String minutesPart = rest == 0 ? "" : " " + rest + " 分";
        return "当初より " + hours + " 時間" + minutesPart + "遅れ";
    }

    /**
     * 確認中の理由の文（Bolt 39gc の行 23。決定 (8)）。何が分かっていて何が分かっていないかを分けて示す（ui_design の原則）: 時系列に反する実績の番号と、
     * 採用済みの実績から導いた状態。確認中でなければ {@code null}。
     */
    private static String underReviewNote(TrackingRecord trackingRecord) {
        if (trackingRecord.underReviewReason().isEmpty()) {
            return null;
        }
        return "時系列に反する実績があります（実績 " + trackingRecord.statusBasisMilestoneNo().orElseThrow() + "）。採用済みの実績から導いた状態は "
                + status(trackingRecord.statusFromAdopted()) + " です。";
    }

    /**
     * 予定区間の項目（S-12 と C-10 で形は同じ。日時の書式と 1 行の表記が社内と荷主で違う。Bolt 27・37f3）。積地と揚地は「→」でなく
     * 「から」でつなぐ（スクリーンリーダーが「右矢印」と読むため。Bolt 26 の U-4。Bolt 26c）。
     */
    private static List<LegView> legs(
            List<ScheduledLeg> legs,
            Function<UtcInstant, String> dateTime,
            BiFunction<Integer, ScheduledLeg, String> summary) {
        return IntStream.range(0, legs.size())
                .mapToObj(i -> new LegView(
                        summary.apply(i + 1, legs.get(i)),
                        dateTime.apply(legs.get(i).departureAt()),
                        dateTime.apply(legs.get(i).arrivalAt())))
                .toList();
    }

    /** 社内の S-12 の 1 行（「区間 n、航海 …」。区間は社内の語）。 */
    private static String legSummary(int legNo, ScheduledLeg leg) {
        return "区間 " + legNo + "、" + customerLegSummary(leg);
    }

    /**
     * 荷主の C-10 の 1 行（「航海 …、積地 から 揚地」）。社内の語「区間」と番号は出さず、順は順序付きのリストの並びで示す（候補は同じ
     * 航海と港を 2 回使わず、予定はつながるので、行は航海と積地・揚地で区別できる。Bolt 37f の開始準備の決定 (4)。Bolt 37f3）。
     */
    private static String customerLegSummary(ScheduledLeg leg) {
        return "航海 " + leg.voyageNumber() + "、" + leg.load().unLocode() + " から "
                + leg.discharge().unLocode();
    }

    private static MilestoneView milestone(
            TrackingRecord trackingRecord, Milestone milestone, UserId viewer, UtcInstant now) {
        boolean adoptable = false;
        String note = null;
        if (trackingRecord.isSupersededDraft(milestone)) {
            note = SUPERSEDED;
        } else if (milestone.state() == MilestoneState.DRAFT) {
            switch (trackingRecord.adoptCandidate(milestone.milestoneNo(), viewer, now)) {
                case MilestoneAdoption.Adopted adopted -> {
                    adoptable = true;
                    // 採用すると確認中になる候補にもボタンを出し、注記を添える（判定は POST と同じ操作。Bolt 39gc の行 15）
                    note = adopted.milestone().state() == MilestoneState.UNDER_REVIEW
                            ? ADOPTION_PLACES_UNDER_REVIEW
                            : null;
                }
                case MilestoneAdoption.SameAsAdopted(Milestone decided) ->
                    note = decided.state() == MilestoneState.UNDER_REVIEW ? SAME_AS_UNDER_REVIEW : SAME_AS_ADOPTED;
                case MilestoneAdoption.Rejected(AdoptionRejectionReason reason, Optional<Milestone> decided) ->
                    // 組に入らない下書きはない（下書きは外部原本だけが作る）ので、候補でない理由は出さない
                    note = reason == AdoptionRejectionReason.NOT_CANDIDATE
                            ? null
                            : adoptionRejection(reason, decided.map(Milestone::state));
            }
        }
        return new MilestoneView(
                "milestone-" + milestone.milestoneNo(),
                "実績 " + milestone.milestoneNo() + "、" + kind(milestone.kind()) + "、"
                        + milestone.location().unLocode(),
                staff(milestone.occurredAt()),
                source(milestone),
                milestoneState(milestone.state()),
                milestone.milestoneNo(),
                adoptable,
                note,
                milestone.state() == MilestoneState.ADOPTED ? SHOWN_TO_CUSTOMER : NOT_SHOWN_TO_CUSTOMER,
                trackingRecord.correctionBlocker(milestone.milestoneNo()).isEmpty(),
                pendingCorrection(trackingRecord, milestone.milestoneNo()),
                appliedCorrections(trackingRecord, milestone.milestoneNo()),
                recordedValue(trackingRecord, milestone.milestoneNo()),
                dismissedCorrections(trackingRecord, milestone.milestoneNo()),
                trackingRecord.draftRevisionBlocker(milestone.milestoneNo()).isEmpty(),
                draftRevision(trackingRecord, milestone.milestoneNo()));
    }

    private static DraftRevisionView draftRevision(TrackingRecord trackingRecord, int milestoneNo) {
        List<String> revisedAt = trackingRecord.draftRevisions().stream()
                .filter(revision -> revision.milestoneNo() == milestoneNo)
                .map(revision -> "下書きの修正 " + staff(revision.revisedAt()))
                .toList();
        return revisedAt.isEmpty()
                ? null
                : new DraftRevisionView(
                        "取り込んだ値 "
                                + plainValue(trackingRecord.recordedMilestones().get(milestoneNo - 1)),
                        revisedAt);
    }

    private static String plainValue(Milestone milestone) {
        return kind(milestone.kind()) + "、" + milestone.location().unLocode() + "、発生 " + staff(milestone.occurredAt());
    }

    static String draftRevisionBlocker(DraftRevisionRefusal refusal) {
        return switch (refusal) {
            case BOOKING_CANCELLED -> "取消済みの予約の追跡です。";
            case MILESTONE_NOT_FOUND -> "その実績はありません。";
            case NOT_CANDIDATE -> "直せるのは採用の候補の下書きだけです。";
            case UNCHANGED, OCCURRED_IN_FUTURE -> "入力を確かめてください。";
        };
    }

    /** 出典の表記（「現場記録 F-118（取得 …）」）。結果の文言にも使う。 */
    static String sourceLabel(SourceKind sourceKind, String reference) {
        return sourceKind(sourceKind) + " " + reference;
    }

    private static String source(Milestone milestone) {
        return sourceLabel(milestone.source().kind(), milestone.source().reference()) + "（取得 "
                + staff(milestone.source().acquiredAt()) + "）";
    }

    // C-10 追跡の照会（荷主。Bolt 27）。日時は荷主の日時表示（UTC を併記しない）、経路版・実績番号・実績の状態は出さない

    /**
     * C-10 の一覧の 1 行。
     *
     * @param trackingNumber 追跡番号
     * @param status 現在状態の表示名
     * @param latestEta 最新の到着見込み
     */
    record CustomerRow(String trackingNumber, String status, String latestEta) {}

    static List<CustomerRow> customerList(RecentTrackingRecords recent) {
        return recent.rows().stream()
                .map(summary -> new CustomerRow(
                        summary.trackingNumber().value(),
                        shownStatus(summary.currentStatus(), summary.cancelled()),
                        customer(summary.latestEta())))
                .toList();
    }

    /**
     * C-10 の照会の結果。
     *
     * @param trackingNumber 追跡番号
     * @param status 現在状態の表示名
     * @param originalEta 当初の到着予定
     * @param latestEta 最新の到着見込み
     * @param lastAcquiredAt 最終取得時刻（荷主の日時表示。なければ「まだありません」。Bolt 39g3）
     * @param legs 予定区間（区間の順）
     * @param milestones 採用済みの主要実績（発生時刻の順）
     */
    record CustomerDetailView(
            String trackingNumber,
            String status,
            String originalEta,
            String latestEta,
            String lastAcquiredAt,
            List<LegView> legs,
            List<CustomerMilestoneView> milestones,
            boolean underReview,
            boolean freshnessExceeded,
            String lastAdoptedText,
            String nextUpdate) {}

    /**
     * C-10 の主要実績の 1 項目。
     *
     * @param summary 種類・場所
     * @param occurredAt 発生時刻
     * @param source 出典（種類・参照）
     * @param acquiredAt 出典の取得時刻（出典と行を分け、括弧を重ねない。Bolt 27 の開発レビュー）
     */
    record CustomerMilestoneView(String summary, String occurredAt, String source, String acquiredAt) {}

    static CustomerDetailView customerDetail(CustomerTrackingView view) {
        return new CustomerDetailView(
                view.trackingNumber().value(),
                shownStatus(view.currentStatus(), view.cancelled()),
                customer(view.originalEta()),
                customer(view.latestEta()),
                view.lastAcquiredAt().map(TrackingRecordViews::customer).orElse(NO_LAST_ACQUIRED_YET),
                legs(view.legs(), TrackingRecordViews::customer, (legNo, leg) -> customerLegSummary(leg)),
                view.milestones().stream()
                        .map(TrackingRecordViews::customerMilestone)
                        .toList(),
                // 確認中と鮮度超過のお知らせ（US-09 AC2・AC3。W9 の Bolt 47）。確認中の実績の中身は荷主に出さない（開示の範囲）
                !view.cancelled() && view.currentStatus() == TrackingStatus.UNDER_REVIEW,
                !view.cancelled() && view.freshnessExceeded(),
                lastAdoptedText(view),
                view.nextExpectedAt().map(TrackingRecordViews::customer).orElse(NEXT_UPDATE_UNDECIDED));
    }

    /** 次回の更新の目安がないときの文。 */
    static final String NEXT_UPDATE_UNDECIDED = "未定";

    /**
     * 鮮度超過のお知らせの「最後に採用した状態」の語。確認中のときは現在の状態が採用した状態でないので、最後に採用した実績の種類で示す（なければ
     * 「まだありません」）。
     */
    private static String lastAdoptedText(CustomerTrackingView view) {
        if (view.currentStatus() != TrackingStatus.UNDER_REVIEW) {
            return status(view.currentStatus());
        }
        return view.milestones().isEmpty()
                ? NO_LAST_ACQUIRED_YET
                : kind(view.milestones().getLast().kind());
    }

    private static CustomerMilestoneView customerMilestone(CustomerMilestone milestone) {
        return new CustomerMilestoneView(
                kind(milestone.kind()) + "、" + milestone.location().unLocode(),
                customer(milestone.occurredAt()),
                sourceLabel(milestone.source().kind(), milestone.source().reference()),
                customer(milestone.source().acquiredAt()));
    }

    private static String customer(UtcInstant instant) {
        return DateTimeDisplay.customer(instant.instant());
    }

    static String staff(UtcInstant instant) {
        return DateTimeDisplay.staff(instant.instant());
    }
}
