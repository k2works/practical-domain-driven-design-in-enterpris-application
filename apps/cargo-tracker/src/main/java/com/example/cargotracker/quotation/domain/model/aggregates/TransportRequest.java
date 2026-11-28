package com.example.cargotracker.quotation.domain.model.aggregates;

import com.example.cargotracker.quotation.domain.events.TransportRequestReviewed;
import com.example.cargotracker.quotation.domain.events.TransportRequestSubmitted;
import com.example.cargotracker.quotation.domain.model.entities.ReviewRecord;
import com.example.cargotracker.quotation.domain.model.entities.TransportRequestVersion;
import com.example.cargotracker.quotation.domain.model.valueobjects.RequiredDocument;
import com.example.cargotracker.quotation.domain.model.valueobjects.ResubmissionRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.ReviewDecision;
import com.example.cargotracker.quotation.domain.model.valueobjects.ReviewRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.RevisionRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.SendBackNotice;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTerms;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.Withdrawal;
import com.example.cargotracker.quotation.domain.model.valueobjects.WithdrawalRejection;
import com.example.cargotracker.shared.annotation.ddd.AggregateRoot;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 輸送要求。荷主が見積りを依頼する輸送条件のまとまりで、本予約までの版と審査記録を持つ。
 * 受け付けない操作（審査中でない、古い版、根拠がないなど）は、利用者が受け止める業務の結果として理由を値で返す。
 */
@AggregateRoot
public final class TransportRequest {

    /** 見積りのイベントで進める状態の並び（{@link #isBefore}）。 */
    private static final List<TransportRequestStatus> QUOTATION_PROGRESSION = List.of(
            TransportRequestStatus.QUOTING,
            TransportRequestStatus.QUOTED,
            TransportRequestStatus.ROUTING,
            TransportRequestStatus.AWAITING_APPROVAL,
            TransportRequestStatus.READY_TO_BOOK,
            TransportRequestStatus.BOOKED);

    /** 本予約の前で、荷主が条件を変更できる状態（US-05 AC1。下書きは出し直し {@link #resubmit} を使う）。 */
    private static final Set<TransportRequestStatus> REVISABLE = EnumSet.of(
            TransportRequestStatus.UNDER_REVIEW,
            TransportRequestStatus.QUOTING,
            TransportRequestStatus.QUOTED,
            TransportRequestStatus.ROUTING,
            TransportRequestStatus.AWAITING_APPROVAL,
            TransportRequestStatus.READY_TO_BOOK);

    private static final int FIRST_VERSION_NO = 1;

    /** 根拠・理由・不足事項の文字数の上限（Q-INV-14、データモデルの VARCHAR(4000)）。文字（コードポイント）で数える（D-22）。 */
    private static final int MAX_TEXT_LENGTH = 4000;

    /** 新しく作った集約の、楽観ロックの版の初期値。 */
    private static final long INITIAL_AGGREGATE_VERSION = 0L;

    private final TransportRequestId id;
    private final TransportRequestNumber number;
    private final CompanyId shipperCompanyId;
    private final long aggregateVersion;
    private final List<ReviewRecord> reviewRecords;
    private final List<ReviewRecord> newReviewRecords = new ArrayList<>();
    private final List<Object> domainEvents = new ArrayList<>();
    private TransportRequestStatus status;
    private TransportRequestVersion currentVersion;
    private boolean versionAddedAfterLoad;
    private Withdrawal withdrawal;

    private TransportRequest(
            TransportRequestId id,
            TransportRequestNumber number,
            CompanyId shipperCompanyId,
            TransportRequestStatus status,
            TransportRequestVersion currentVersion,
            List<ReviewRecord> reviewRecords,
            long aggregateVersion) {
        this.id = Objects.requireNonNull(id, "id");
        this.number = Objects.requireNonNull(number, "number");
        this.shipperCompanyId = Objects.requireNonNull(shipperCompanyId, "shipperCompanyId");
        this.status = Objects.requireNonNull(status, "status");
        this.currentVersion = Objects.requireNonNull(currentVersion, "currentVersion");
        this.reviewRecords = new ArrayList<>(reviewRecords);
        this.aggregateVersion = aggregateVersion;
    }

    /**
     * 輸送要求を提出する。最初の版を作って審査中にし、DE-01 を生成する。
     * 業務番号は初回の提出で振ったものを受け取り、以後変えない（Q-INV-13）。
     */
    public static TransportRequest submit(
            TransportRequestId id,
            TransportRequestNumber number,
            CompanyId shipperCompanyId,
            ShipmentTerms terms,
            UserId submittedBy,
            UtcInstant submittedAt) {
        TransportRequestVersion firstVersion =
                new TransportRequestVersion(FIRST_VERSION_NO, terms, submittedBy, submittedAt);
        TransportRequest request = new TransportRequest(
                id,
                number,
                shipperCompanyId,
                TransportRequestStatus.UNDER_REVIEW,
                firstVersion,
                List.of(),
                INITIAL_AGGREGATE_VERSION);
        request.domainEvents.add(new TransportRequestSubmitted(
                id.value(), FIRST_VERSION_NO, shipperCompanyId, submittedAt, number.text()));
        return request;
    }

    /**
     * 保存されている状態から輸送要求を組み立てる（リポジトリが使う）。イベントは生成しない。
     *
     * @param aggregateVersion 楽観ロックの版（保存したときの集約の版。ARCH-HO-01 の期待版）
     */
    public static TransportRequest reconstitute(
            TransportRequestId id,
            TransportRequestNumber number,
            CompanyId shipperCompanyId,
            TransportRequestStatus status,
            TransportRequestVersion currentVersion,
            List<ReviewRecord> reviewRecords,
            long aggregateVersion) {
        return new TransportRequest(
                id, number, shipperCompanyId, status, currentVersion, reviewRecords, aggregateVersion);
    }

    /**
     * 取下げの記録を持つ保存されている状態から輸送要求を組み立てる（取り下げていなければ {@code withdrawal} は null）。
     *
     * @param withdrawal 取下げの記録（なければ null）
     */
    public static TransportRequest reconstitute(
            TransportRequestId id,
            TransportRequestNumber number,
            CompanyId shipperCompanyId,
            TransportRequestStatus status,
            TransportRequestVersion currentVersion,
            List<ReviewRecord> reviewRecords,
            long aggregateVersion,
            Withdrawal withdrawal) {
        TransportRequest request =
                reconstitute(id, number, shipperCompanyId, status, currentVersion, reviewRecords, aggregateVersion);
        request.withdrawal = withdrawal;
        return request;
    }

    /**
     * 審査を確定する（US-02 AC1）。審査中で、対象の版が現在の版のときだけ行え（Q-INV-04・14）、見積り作成中にする。
     *
     * @return 受け付けなかった理由（受け付けたら空）
     */
    public Optional<ReviewRejection> approve(
            int targetVersionNo, UserId reviewer, String rationale, UtcInstant decidedAt) {
        return review(targetVersionNo, ReviewDecision.APPROVED, reviewer, rationale, null, decidedAt);
    }

    /**
     * 差し戻す（US-02 AC2）。審査中で、対象の版が現在の版のときだけ行え（Q-INV-04・14）、下書きにする。
     * 不足事項は任意で、空白だけなら記録しない。
     *
     * @return 受け付けなかった理由（受け付けたら空）
     */
    public Optional<ReviewRejection> sendBack(
            int targetVersionNo, UserId reviewer, String reason, String missingItems, UtcInstant decidedAt) {
        return review(targetVersionNo, ReviewDecision.SENT_BACK, reviewer, reason, missingItems, decidedAt);
    }

    /**
     * 再提出する（Q-INV-15）。下書きのときだけ行え、版番号を 1 増やした新しい版を作って審査中にし、DE-01 を生成する。
     * 輸送条件は、提出と同じ検証（輸送条件の入力の検証）を通したものを受け取る。業務番号は変えない（Q-INV-13）。
     *
     * @return 受け付けなかった理由（受け付けたら空）
     */
    public Optional<ResubmissionRejection> resubmit(ShipmentTerms terms, UserId submittedBy, UtcInstant submittedAt) {
        Optional<ResubmissionRejection> rejection = checkResubmittable();
        if (rejection.isPresent()) {
            return rejection;
        }
        addVersion(terms, submittedBy, submittedAt);
        return Optional.empty();
    }

    /**
     * 本予約の前に輸送条件を変更する（US-05 AC1。Bolt 62）。承認を要さず、旧版を残して版番号を 1 増やした新しい版を作り、審査中にして
     * DE-01 を生成する。旧版の見積りは、呼び出し側が同じトランザクションで無効にする（{@link Quotation#voidByTermsRevision}）。
     *
     * @param baseVersionNo 荷主が見ていた版番号。現在の版でなければ上書きしない
     * @return 受け付けなかった理由（受け付けたら空）
     */
    public Optional<RevisionRejection> revise(
            int baseVersionNo, ShipmentTerms terms, UserId submittedBy, UtcInstant submittedAt) {
        Optional<RevisionRejection> rejection = checkRevisable(baseVersionNo);
        if (rejection.isPresent()) {
            return rejection;
        }
        addVersion(terms, submittedBy, submittedAt);
        return Optional.empty();
    }

    /**
     * 本予約の前に取り下げる（US-05 AC2。Bolt 63）。承認を要さず、理由を伴って取下げ済み（値は {@code WITHDRAWN}）にする。版は作らない。
     * 取り下げられるのは下書きと、条件を変更できる状態（本予約の前のすべて）。有効な見積りは、呼び出し側が同じトランザクションで無効にする
     * （{@link Quotation#voidByTermsRevision}）。取下げは元に戻せない。
     *
     * @param baseVersionNo 荷主が見ていた版番号。現在の版でなければ受け付けない
     * @return 受け付けなかった理由（受け付けたら空）
     */
    public Optional<WithdrawalRejection> withdraw(int baseVersionNo, UserId by, String reason, UtcInstant at) {
        Optional<WithdrawalRejection> rejection = checkWithdrawable(baseVersionNo);
        if (rejection.isPresent()) {
            return rejection;
        }
        String normalized = blankToNull(reason);
        if (normalized == null) {
            return Optional.of(WithdrawalRejection.REASON_REQUIRED);
        }
        if (tooLong(normalized)) {
            return Optional.of(WithdrawalRejection.REASON_TOO_LONG);
        }
        withdrawal = new Withdrawal(normalized, by, at);
        status = TransportRequestStatus.WITHDRAWN;
        return Optional.empty();
    }

    /** 取り下げられる状態と版かを確かめる（理由は確かめない）。画面の入口の出し分けにも使う。 */
    public Optional<WithdrawalRejection> checkWithdrawable(int baseVersionNo) {
        if (status != TransportRequestStatus.DRAFT && !REVISABLE.contains(status)) {
            return Optional.of(WithdrawalRejection.NOT_WITHDRAWABLE);
        }
        return baseVersionNo == currentVersion.versionNo()
                ? Optional.empty()
                : Optional.of(WithdrawalRejection.STALE_VERSION);
    }

    /** 荷主の取下げの記録。見積りの辞退で終わった輸送要求（US-24）は持たない。 */
    public Optional<Withdrawal> withdrawal() {
        return Optional.ofNullable(withdrawal);
    }

    /** 条件を変更できるかを確かめる。書類の中身を保存する前に確かめ、受け付けない変更でファイルを残さないために使う。 */
    public Optional<RevisionRejection> checkRevisable(int baseVersionNo) {
        if (!REVISABLE.contains(status)) {
            return Optional.of(RevisionRejection.NOT_REVISABLE);
        }
        return baseVersionNo == currentVersion.versionNo()
                ? Optional.empty()
                : Optional.of(RevisionRejection.STALE_VERSION);
    }

    private void addVersion(ShipmentTerms terms, UserId submittedBy, UtcInstant submittedAt) {
        int versionNo = currentVersion.versionNo() + 1;
        currentVersion = new TransportRequestVersion(versionNo, terms, submittedBy, submittedAt);
        versionAddedAfterLoad = true;
        status = TransportRequestStatus.UNDER_REVIEW;
        domainEvents.add(
                new TransportRequestSubmitted(id.value(), versionNo, shipperCompanyId, submittedAt, number.text()));
    }

    /**
     * 見積りが提示されたことを受けて、見積提示済みにする（DE-03 の購読。US-03）。見積り作成中で、見積りの対象の版が現在の版のときだけ変え、
     * ほかのときは何もしない（イベントは少なくとも 1 回届くため、2 回目は変えない）。
     *
     * @param quotedVersionNo 見積りの対象の版番号
     * @return 状態を変えたら true
     */
    public boolean markQuotationPresented(int quotedVersionNo) {
        if (!isBefore(TransportRequestStatus.QUOTED) || quotedVersionNo != currentVersion.versionNo()) {
            return false;
        }
        status = TransportRequestStatus.QUOTED;
        return true;
    }

    /**
     * 荷主が見積りを辞退したことを受けて、辞退で終了にする（DE-17 の受け取り。US-24 AC2。W9 の Bolt 48-1。台帳 D-173）。見積り作成中・
     * 見積提示済みで、辞退した見積りの対象の版が現在の版のときだけ変える（DE-03 より先に DE-17 が届いても見積り作成中から終了にし、遅れて
     * 届いた DE-03 では戻らない。{@link #markQuotationPresented} は見積り作成中だけを変える）。経路設計中以降（詳細経路設計を依頼した後は
     * 辞退できない）・審査中・下書きは変えない。
     *
     * @param quotedVersionNo 辞退した見積りの対象の版番号
     * @return 状態を変えたら true
     */
    public boolean markWithdrawn(int quotedVersionNo) {
        if (quotedVersionNo != currentVersion.versionNo()
                || (status != TransportRequestStatus.QUOTING && status != TransportRequestStatus.QUOTED)) {
            return false;
        }
        status = TransportRequestStatus.WITHDRAWN;
        return true;
    }

    /** 現在の版が {@code versionNo} で、辞退で終了にしているか（DE-17 の再配信の判定。W9 の Bolt 48-1）。 */
    public boolean isWithdrawn(int versionNo) {
        return versionNo == currentVersion.versionNo() && status == TransportRequestStatus.WITHDRAWN;
    }

    /**
     * 荷主が詳細経路設計を依頼したことを受けて、経路設計中にする（DE-16 の受け取り。US-24 AC1。Bolt 12）。
     * 見積り作成中・見積提示済みで、依頼した見積りの対象の版が現在の版のときだけ変える。DE-03 より先に DE-16 が届いても
     * 経路設計中にし、遅れて届いた DE-03 では戻らない（{@link #markQuotationPresented} は見積り作成中だけを変える）。
     *
     * @param quotedVersionNo 依頼した見積りの対象の版番号
     * @return 状態を変えたら true（すでに経路設計中なら false。冪等）
     */
    public boolean markRoutingRequested(int quotedVersionNo) {
        if (!isBefore(TransportRequestStatus.ROUTING) || quotedVersionNo != currentVersion.versionNo()) {
            return false;
        }
        status = TransportRequestStatus.ROUTING;
        return true;
    }

    /**
     * 経路版が見積りに割り当てられたことを受けて、荷主承認待ちにする（DE-21 の受け取り。US-24 AC4。Bolt 20）。
     *
     * @param quotedVersionNo 見積りの対象の版番号
     * @return 状態を変えたら true
     */
    public boolean markAwaitingApproval(int quotedVersionNo) {
        if (!isBefore(TransportRequestStatus.AWAITING_APPROVAL) || quotedVersionNo != currentVersion.versionNo()) {
            return false;
        }
        status = TransportRequestStatus.AWAITING_APPROVAL;
        return true;
    }

    /**
     * 荷主が見積りと経路を承認したことを受けて、予約待ちにする（DE-04 の受け取り。US-24 AC4。Bolt 20）。
     *
     * @param quotedVersionNo 見積りの対象の版番号
     * @return 状態を変えたら true
     */
    public boolean markReadyToBook(int quotedVersionNo) {
        if (!isBefore(TransportRequestStatus.READY_TO_BOOK) || quotedVersionNo != currentVersion.versionNo()) {
            return false;
        }
        status = TransportRequestStatus.READY_TO_BOOK;
        return true;
    }

    /**
     * 荷主の承認の後に失効した見積りの再見積りを提示したことを受けて、荷主承認待ちへ戻す（DE-24 の受け取り。D-85。Bolt 35b2）。
     * 同じ版で、予約待ちなら荷主承認待ちに戻し、それより手前なら荷主承認待ちに進める（ほかのイベントの遅れ）。荷主承認待ちなら変えず
     * （冪等）、予約確定済みは変えない（D-87）。見積りのイベントで進める状態の並びで唯一戻す操作で、届く順の入れ替わりの守り（新しい
     * 見積りがまだ荷主承認待ちのときだけ戻す）は listener が持つ（ADR-018）。この操作は見積りを知らない。
     *
     * @param quotedVersionNo 見積りの対象の版番号
     * @return 状態を変えたら true
     */
    public boolean returnToAwaitingApproval(int quotedVersionNo) {
        if (quotedVersionNo != currentVersion.versionNo()) {
            return false;
        }
        if (status != TransportRequestStatus.READY_TO_BOOK && !isBefore(TransportRequestStatus.AWAITING_APPROVAL)) {
            return false;
        }
        status = TransportRequestStatus.AWAITING_APPROVAL;
        return true;
    }

    /**
     * 現在の版が {@code versionNo} で、ちょうど荷主承認待ちか（予約待ち・予約確定済みは含めない）。再見積りの提示を受けた戻しが
     * すでに届いているかの判定に使う（DE-24。ADR-018。Bolt 35b2）。
     */
    public boolean isAwaitingApproval(int versionNo) {
        return versionNo == currentVersion.versionNo() && status == TransportRequestStatus.AWAITING_APPROVAL;
    }

    /**
     * 本予約を確定したことを受けて、予約確定済みにする（予約の DE-07 の listener が見積りの公開 API で呼ぶ。US-04 AC1。Bolt 23）。
     * 見積りのイベントで進める状態の並びで予約確定済みより前なら進める。本予約は荷主が承認した見積りからだけ確定するが（ADR-016）、
     * 荷主の承認の DE-04 の配信より DE-07 が先に届くと輸送要求はまだ荷主承認待ちにあるため、予約待ちに限らない（Bolt 23 レビュー H-1）。
     *
     * @param quotedVersionNo 見積りの対象の版番号
     * @return 状態を変えたら true
     */
    public boolean markBooked(int quotedVersionNo) {
        if (!isBefore(TransportRequestStatus.BOOKED) || quotedVersionNo != currentVersion.versionNo()) {
            return false;
        }
        status = TransportRequestStatus.BOOKED;
        return true;
    }

    /**
     * 現在の版が {@code versionNo} で、見積りのイベントで進める状態の並びで {@code target} まで進んでいるか（Bolt 20 レビュー）。
     * 見積りのイベントの再配信や、遅れて届いたイベントを、状態を変えずに受け流してよいかの判定に使う。
     */
    public boolean hasReached(TransportRequestStatus target, int versionNo) {
        return versionNo == currentVersion.versionNo()
                && QUOTATION_PROGRESSION.indexOf(status) >= QUOTATION_PROGRESSION.indexOf(target);
    }

    /**
     * 見積りのイベントで進める状態の並び（見積り作成中 → 見積提示済み → 経路設計中 → 荷主承認待ち → 予約待ち → 予約確定済み）で、いまの状態が
     * {@code target} より前か。見積りのイベントは別のトランザクションで届き順が入れ替わり得るため、先の状態へだけ進め、戻さない
     * （DE-16 と DE-03 と同じ。Bolt 12 レビュー R-04）。審査中・下書きは並びの外で、進めない。例外は再見積りの提示で荷主承認待ちへ
     * 戻す {@link #returnToAwaitingApproval}（DE-24。届く順の守りは listener が持つ。ADR-018。Bolt 35b2）。
     */
    private boolean isBefore(TransportRequestStatus target) {
        int current = QUOTATION_PROGRESSION.indexOf(status);
        return current >= 0 && current < QUOTATION_PROGRESSION.indexOf(target);
    }

    /**
     * 再提出できるかを確かめる（Q-INV-15）。書類の中身を保存する前に確かめ、受け付けない再提出でファイルを残さないために使う。
     *
     * @return 受け付けない理由（再提出できるなら空）
     */
    public Optional<ResubmissionRejection> checkResubmittable() {
        return status == TransportRequestStatus.DRAFT ? Optional.empty() : Optional.of(ResubmissionRejection.NOT_DRAFT);
    }

    private Optional<ReviewRejection> review(
            int targetVersionNo,
            ReviewDecision decision,
            UserId reviewer,
            String rationale,
            String missingItems,
            UtcInstant decidedAt) {
        if (status != TransportRequestStatus.UNDER_REVIEW) {
            return Optional.of(ReviewRejection.NOT_UNDER_REVIEW);
        }
        if (targetVersionNo != currentVersion.versionNo()) {
            return Optional.of(ReviewRejection.STALE_VERSION);
        }
        String normalizedRationale = blankToNull(rationale);
        String normalizedMissingItems = blankToNull(missingItems);
        if (normalizedRationale == null) {
            return Optional.of(ReviewRejection.RATIONALE_REQUIRED);
        }
        if (tooLong(normalizedRationale)) {
            return Optional.of(ReviewRejection.RATIONALE_TOO_LONG);
        }
        if (tooLong(normalizedMissingItems)) {
            return Optional.of(ReviewRejection.MISSING_ITEMS_TOO_LONG);
        }
        ReviewRecord reviewRecord = new ReviewRecord(
                UUID.randomUUID(),
                targetVersionNo,
                decision,
                reviewer,
                normalizedRationale,
                normalizedMissingItems,
                decidedAt);
        reviewRecords.add(reviewRecord);
        newReviewRecords.add(reviewRecord);
        status = decision == ReviewDecision.APPROVED ? TransportRequestStatus.QUOTING : TransportRequestStatus.DRAFT;
        domainEvents.add(
                new TransportRequestReviewed(id.value(), targetVersionNo, decision.name(), reviewer, decidedAt));
        return Optional.empty();
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static boolean tooLong(String text) {
        return text != null && text.codePointCount(0, text.length()) > MAX_TEXT_LENGTH;
    }

    public TransportRequestId id() {
        return id;
    }

    public TransportRequestNumber number() {
        return number;
    }

    public CompanyId shipperCompanyId() {
        return shipperCompanyId;
    }

    public TransportRequestStatus status() {
        return status;
    }

    public TransportRequestVersion currentVersion() {
        return currentVersion;
    }

    /**
     * 版と書類番号で必要書類を探す。取得できるのは現在の版の書類だけで、前の版の書類番号は見つからない扱いにする
     * （前の版の書類は、引き継いでいれば現在の版にある。Bolt 6〜8 レビュー R-10・R-19）。
     */
    public Optional<RequiredDocument> document(int versionNo, int documentNo) {
        if (versionNo != currentVersion.versionNo()) {
            return Optional.empty();
        }
        return currentVersion.terms().documents().stream()
                .filter(document -> document.documentNo() == documentNo)
                .findFirst();
    }

    /** 審査記録（版番号の順）。 */
    public List<ReviewRecord> reviewRecords() {
        return List.copyOf(reviewRecords);
    }

    /**
     * 荷主に見せる差戻しの知らせ。差し戻されて下書きのとき、現在の版への差戻しの理由と不足事項を返す。
     * 出し直して新しい版になったら、前の版への差戻しは示さない。
     */
    public Optional<SendBackNotice> sendBackNotice() {
        if (status != TransportRequestStatus.DRAFT) {
            return Optional.empty();
        }
        return reviewRecords.reversed().stream()
                .filter(reviewRecord -> reviewRecord.versionNo() == currentVersion.versionNo())
                .filter(reviewRecord -> reviewRecord.decision() == ReviewDecision.SENT_BACK)
                .findFirst()
                .map(reviewRecord -> new SendBackNotice(reviewRecord.rationale(), reviewRecord.missingItems()));
    }

    /**
     * 読み込んだ後（または作った後）に作った版（再提出の版）。リポジトリは更新のときに、これがあるときだけ版と必要書類の行を追加する
     * （新しい事実だけを書く。Bolt 5 レビュー R-03、Bolt 6〜8 レビュー R-07）。最初の版は保存（{@code save}）が書く。
     */
    public Optional<TransportRequestVersion> newVersion() {
        return versionAddedAfterLoad ? Optional.of(currentVersion) : Optional.empty();
    }

    /** 読み込んだ後（または作った後）に足した審査記録。リポジトリは更新のときに、これだけを追加する。 */
    public List<ReviewRecord> newReviewRecords() {
        return List.copyOf(newReviewRecords);
    }

    /**
     * 楽観ロックの版（読み込んだときの集約の版）。リポジトリが更新のときに照合する。
     * 更新しても、このインスタンスの版は変わらない。1 つのトランザクションで読み込んだ集約は 1 回だけ更新し、
     * もう一度変えるときは読み込み直す（同じインスタンスで 2 回更新すると、2 回目は競合として失敗する）。
     */
    public long aggregateVersion() {
        return aggregateVersion;
    }

    public List<Object> domainEvents() {
        return List.copyOf(domainEvents);
    }

    public void clearDomainEvents() {
        domainEvents.clear();
    }
}
