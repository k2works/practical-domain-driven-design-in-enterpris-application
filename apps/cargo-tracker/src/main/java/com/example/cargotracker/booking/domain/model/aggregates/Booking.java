package com.example.cargotracker.booking.domain.model.aggregates;

import com.example.cargotracker.booking.domain.events.BookingConfirmed;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.entities.BookingVersion;
import com.example.cargotracker.booking.domain.model.rules.BookableCargoPolicy;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecision;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentHandover;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentOutcome;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingCondition;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingConditions;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingTerms;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhaseRefusal;
import com.example.cargotracker.shared.annotation.ddd.AggregateRoot;
import com.example.cargotracker.shared.annotation.ddd.CoreConcept;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * 貨物予約。本予約で確定した輸送の契約で、予約版と追跡番号を持つ（集約ルート。US-04、BR-01。Bolt 23）。
 * 予約版は不変で（B-INV-08）、変更は新しい予約版になる（US-05）。確定の 5 条件がそろったときだけ作る（B-INV-01）。
 * 見積りの有効性（commit 時刻での失効）は見積りが判定し、その結果を確定条件の「有効な見積り」として受け取る（ADR-016）。
 * 追跡の集荷・引渡しの通知（DE-09・DE-10）で状態と輸送段階を進め、段は戻さない（Bolt 39g2。予約は追跡のイベントを購読せず、追跡が予約の公開 API を呼ぶ）。
 */
@AggregateRoot
@CoreConcept
public final class Booking {

    private static final long INITIAL_AGGREGATE_VERSION = 0;
    private static final int FIRST_VERSION_NO = 1;
    private static final int MAX_AMENDMENT_DETAIL_LENGTH = 4000;
    private static final int MAX_DECISION_NOTE_LENGTH = 4000;

    private final BookingId id;
    private final TrackingNumber trackingNumber;
    private final BookingStatus status;
    private final TransportPhase transportPhase;
    private final List<BookingVersion> versions;
    private final long aggregateVersion;
    private final List<AmendmentRequest> amendmentRequests;

    private Booking(
            BookingId id,
            TrackingNumber trackingNumber,
            BookingStatus status,
            TransportPhase transportPhase,
            List<BookingVersion> versions,
            long aggregateVersion,
            List<AmendmentRequest> amendmentRequests) {
        this.amendmentRequests = amendmentRequests.stream()
                .sorted(Comparator.comparingInt(AmendmentRequest::requestNo))
                .toList();
        this.id = Objects.requireNonNull(id, "id");
        this.trackingNumber = Objects.requireNonNull(trackingNumber, "trackingNumber");
        this.status = Objects.requireNonNull(status, "status");
        this.transportPhase = Objects.requireNonNull(transportPhase, "transportPhase");
        if (versions.isEmpty()) {
            throw new IllegalArgumentException("予約版が 1 つ以上必要です");
        }
        this.versions = versions.stream()
                .sorted(Comparator.comparingInt(BookingVersion::versionNo))
                .toList();
        this.aggregateVersion = aggregateVersion;
    }

    /**
     * 本予約を確定する（US-04 AC1、B-INV-01）。5 条件がそろえば、予約版 1・追跡番号・commit 時刻・確定者を持つ貨物予約を作り、
     * DE-07 を返す。特殊貨物を含めば確定しない（B-INV-04。不足条件より先に判定する。Bolt 35）。1 つでも欠ければ確定せず、欠けた
     * 条件を示す。
     *
     * @param id 新しい予約 ID
     * @param conditions 確定条件
     * @param terms 予約条件（見積りの写し）
     * @param trackingNumber 発行した追跡番号
     * @param confirmedBy 確定した営業担当者の利用者 ID
     * @param committedAt commit 時刻（ADR-016）
     * @return 確定した貨物予約と DE-07
     * @throws SpecialCargoRejected 特殊貨物を含むとき
     * @throws BookingConfirmationRejected 確定条件が欠けているとき
     */
    public static BookingConfirmation confirm(
            BookingId id,
            BookingConditions conditions,
            BookingTerms terms,
            TrackingNumber trackingNumber,
            UUID confirmedBy,
            UtcInstant committedAt) {
        Objects.requireNonNull(conditions, "conditions");
        Objects.requireNonNull(terms, "terms");
        if (!BookableCargoPolicy.bookable(terms.cargoCategory())) {
            throw new SpecialCargoRejected(terms.cargoCategory());
        }
        List<BookingCondition> missing = conditions.missing();
        if (!missing.isEmpty()) {
            throw new BookingConfirmationRejected(missing);
        }
        BookingVersion version = new BookingVersion(FIRST_VERSION_NO, terms, confirmedBy, committedAt);
        Booking booking = new Booking(
                id,
                trackingNumber,
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                List.of(version),
                INITIAL_AGGREGATE_VERSION,
                List.of());
        return new BookingConfirmation(
                booking,
                new BookingConfirmed(
                        id.value(),
                        version.versionNo(),
                        trackingNumber.value(),
                        terms.quotationId(),
                        terms.transportRequestId(),
                        terms.transportRequestVersionNo(),
                        terms.transportRequestNumber(),
                        terms.routingCaseNumber(),
                        terms.routeVersionNo(),
                        committedAt,
                        INITIAL_AGGREGATE_VERSION,
                        terms.shipperCompanyId(),
                        terms.consigneeCompanyId()));
    }

    /**
     * 保存されている状態から貨物予約を組み立てる（リポジトリが使う）。
     */
    public static Booking reconstitute(
            BookingId id,
            TrackingNumber trackingNumber,
            BookingStatus status,
            TransportPhase transportPhase,
            List<BookingVersion> versions,
            long aggregateVersion) {
        return reconstitute(id, trackingNumber, status, transportPhase, versions, aggregateVersion, List.of());
    }

    /**
     * 変更・取消申請を持つ貨物予約を、保存されている状態から組み立てる（Bolt 64）。
     */
    public static Booking reconstitute(
            BookingId id,
            TrackingNumber trackingNumber,
            BookingStatus status,
            TransportPhase transportPhase,
            List<BookingVersion> versions,
            long aggregateVersion,
            List<AmendmentRequest> amendmentRequests) {
        return new Booking(
                id,
                trackingNumber,
                status,
                transportPhase,
                List.copyOf(versions),
                aggregateVersion,
                List.copyOf(amendmentRequests));
    }

    /**
     * 変更・取消しを申請する（US-05 AC3。Bolt 64）。予約の状態は変えず、申請が営業の承認待ちになる（B-INV-06）。集荷の後の予約も申請を
     * 記録する（AC6）。そのときは承認を待たせず、呼び手が同じ処理で有人対応へ引き継ぐ（{@link #afterPickup()}・{@link #handOver}。
     * B-INV-07）。
     *
     * @param kind 種類
     * @param detail 内容と理由（前後の空白を除いて 1〜4,000 文字）
     * @param requestedBy 申請する荷主担当者の利用者 ID
     * @param requestedAt 申請の時刻
     * @return 受け付けた予約と申請か、受け付けない理由。保存のときの版はリポジトリが増やす
     */
    public AmendmentRequestResult requestAmendment(
            AmendmentKind kind, String detail, UUID requestedBy, UtcInstant requestedAt) {
        Optional<AmendmentRejection> refused = checkRequestable();
        if (refused.isPresent()) {
            return new AmendmentRequestResult.Refused(refused.get());
        }
        String stripped = detail.strip();
        if (stripped.isEmpty()) {
            return new AmendmentRequestResult.Refused(AmendmentRejection.DETAIL_REQUIRED);
        }
        if (stripped.codePointCount(0, stripped.length()) > MAX_AMENDMENT_DETAIL_LENGTH) {
            return new AmendmentRequestResult.Refused(AmendmentRejection.DETAIL_TOO_LONG);
        }
        AmendmentRequest request = new AmendmentRequest(
                amendmentRequests.size() + 1, kind, AmendmentStatus.PENDING, stripped, requestedBy, requestedAt);
        List<AmendmentRequest> added =
                Stream.concat(amendmentRequests.stream(), Stream.of(request)).toList();
        return new AmendmentRequestResult.Accepted(
                new Booking(id, trackingNumber, status, transportPhase, versions, aggregateVersion, added), request);
    }

    /**
     * 期待版（画面を開いたときの予約の版）が、いまの版と違うか。違えば、ほかの操作で更新されているので、変更を受け付けない
     * （US-05 AC7、B-INV-09。Bolt 67）。
     */
    public boolean differsFrom(long expectedVersion) {
        return aggregateVersion != expectedVersion;
    }

    /** 集荷の後の予約か（輸送中か完了。通常の変更・取消しは受け付けず、有人対応へ引き継ぐ。B-INV-07）。 */
    public boolean afterPickup() {
        return status == BookingStatus.IN_TRANSIT || status == BookingStatus.COMPLETED;
    }

    /** 承認待ちの申請。なければ空（予約につき 1 件まで。B-INV-13）。 */
    public Optional<AmendmentRequest> pendingRequest() {
        return amendmentRequests.stream()
                .filter(request -> request.status() == AmendmentStatus.PENDING)
                .findFirst();
    }

    /**
     * 承認待ちの申請を有人対応へ引き継ぐ（US-05 AC6、B-INV-07。Bolt 66）。予約の状態は変えない。
     *
     * @param requestNo 承認待ちの申請の番号
     * @param handover 引き継いだ時刻と有人案件の受付番号
     * @return 引き継いだ予約と申請
     * @throws IllegalStateException 申請が承認待ちでないとき
     */
    public AmendmentHandoverResult handOver(int requestNo, AmendmentHandover handover) {
        AmendmentRequest handedOver = amendmentRequest(requestNo).handedOver(handover);
        return new AmendmentHandoverResult(
                new Booking(
                        id, trackingNumber, status, transportPhase, versions, aggregateVersion, replacing(handedOver)),
                handedOver);
    }

    private List<AmendmentRequest> replacing(AmendmentRequest changed) {
        return amendmentRequests.stream()
                .map(each -> each.requestNo() == changed.requestNo() ? changed : each)
                .toList();
    }

    /**
     * いま荷主が変更・取消しの依頼を送れるか。集荷の後の依頼は有人対応へ引き継ぐので受け付ける（US-05 AC6）。集荷の前は
     * {@link #checkAmendable()} のとおり。
     *
     * @return 送れなければその理由。送れれば空
     */
    public Optional<AmendmentRejection> checkRequestable() {
        return afterPickup() ? Optional.empty() : checkAmendable();
    }

    /** 確定済みで、まだ集荷していないか（承認を待つ申請と、申請の承認の前提。B-INV-06）。 */
    private boolean confirmedBeforePickup() {
        return status == BookingStatus.CONFIRMED && transportPhase == TransportPhase.BEFORE_PICKUP;
    }

    /**
     * いま営業の承認を待つ変更・取消しを申請できるか（画面が入口を出すかの判定にも使う。集荷の後の引き継ぎの入口は
     * {@link #afterPickup()}）。
     *
     * @return 申請できなければその理由。できれば空
     */
    public Optional<AmendmentRejection> checkAmendable() {
        if (status == BookingStatus.CANCELLED) {
            return Optional.of(AmendmentRejection.CANCELLED);
        }
        if (status == BookingStatus.AMENDING) {
            return Optional.of(AmendmentRejection.UNDER_AMENDMENT);
        }
        if (!confirmedBeforePickup()) {
            return Optional.of(AmendmentRejection.NOT_BEFORE_PICKUP);
        }
        if (pendingRequest().isPresent()) {
            return Optional.of(AmendmentRejection.ALREADY_PENDING);
        }
        return Optional.empty();
    }

    /**
     * 取消しの申請を承認して取り消す（US-05 AC5。Bolt 65）。追跡の実績の確かめは、呼び手が承認の前に追跡へ同期で行う（B-INV-06。ADR-024）。
     *
     * @param requestNo 申請番号（ある番号を呼び手が確かめる）
     * @param decidedBy 承認する営業担当者の利用者 ID
     * @param decidedAt 承認の時刻
     * @param note 判断の理由（前後の空白を除いて 1〜4,000 文字）
     * @return 取消済みの予約と判断した申請か、受け付けない理由
     */
    public AmendmentDecisionResult approveCancellation(
            int requestNo, UUID decidedBy, UtcInstant decidedAt, String note) {
        AmendmentRequest request = amendmentRequest(requestNo);
        if (request.status() != AmendmentStatus.PENDING) {
            return refusedDecision(AmendmentDecisionRejection.ALREADY_DECIDED);
        }
        if (request.kind() != AmendmentKind.CANCELLATION) {
            return refusedDecision(AmendmentDecisionRejection.NOT_CANCELLATION);
        }
        if (!confirmedBeforePickup()) {
            return refusedDecision(AmendmentDecisionRejection.NOT_BEFORE_PICKUP);
        }
        return decide(
                request,
                AmendmentStatus.APPROVED,
                BookingStatus.CANCELLED,
                versions,
                new Decision(decidedBy, decidedAt, note, Optional.empty()));
    }

    /**
     * 変更の申請を承認する（US-05 AC4。Bolt 65-1）。料金か経路に影響すれば、版を保持したまま現在の版の写しを次の版として足し、予約を
     * 変更中にする（B-INV-08）。影響がなければ確定済みのまま。追跡の実績の確かめは呼び手が行う（B-INV-06。ADR-024）。
     *
     * @param requestNo 申請番号（ある番号を呼び手が確かめる）
     * @param decidedBy 承認する営業担当者の利用者 ID
     * @param decidedAt 承認の時刻
     * @param note 判断の理由（前後の空白を除いて 1〜4,000 文字）
     * @param impact 料金と経路への影響
     * @return 判断した予約と申請か、受け付けない理由
     */
    public AmendmentDecisionResult approveChange(
            int requestNo, UUID decidedBy, UtcInstant decidedAt, String note, AmendmentImpact impact) {
        Objects.requireNonNull(impact, "impact");
        AmendmentRequest request = amendmentRequest(requestNo);
        if (request.status() != AmendmentStatus.PENDING) {
            return refusedDecision(AmendmentDecisionRejection.ALREADY_DECIDED);
        }
        if (request.kind() != AmendmentKind.CHANGE) {
            return refusedDecision(AmendmentDecisionRejection.NOT_CHANGE);
        }
        if (!confirmedBeforePickup()) {
            return refusedDecision(AmendmentDecisionRejection.NOT_BEFORE_PICKUP);
        }
        Decision decision = new Decision(decidedBy, decidedAt, note, Optional.of(impact));
        if (!impact.any()) {
            return decide(request, AmendmentStatus.APPROVED, status, versions, decision);
        }
        BookingVersion amending = BookingVersion.underAmendment(
                currentVersion().versionNo() + 1, currentVersion().terms());
        return decide(request, AmendmentStatus.APPROVED, BookingStatus.AMENDING, versionsWith(amending), decision);
    }

    /**
     * 予約の変更の承認によらない再設計の確定を割り当てる（{@link #reassignRoute(String, int, int, UUID, UtcInstant, boolean)} の
     * {@code amendmentTriggered} が偽の場合）。
     */
    public RouteReassignmentChange reassignRoute(
            String routingCaseNumber,
            int previousRouteVersionNo,
            int routeVersionNo,
            UUID confirmedBy,
            UtcInstant committedAt) {
        return reassignRoute(
                routingCaseNumber, previousRouteVersionNo, routeVersionNo, confirmedBy, committedAt, false);
    }
    /**
     * 再設計で確定した新しい経路版を予約に割り当てる（US-08 AC1、B-INV-08。Bolt 84-2）。現在の合意の経路版が差し替え前と一致するときだけ、
     * 経路版番号だけを新しい版に変えた前の版の写しを、確定済みの新しい予約版として足す（前の版は変えない。確定者は経路設計者、
     * 確定の時刻は新しい経路版の確定時刻）。予約の状態は変えず、現在の合意は新しい版になる。確定済みまたは輸送中の予約が対象で、
     * 取消済み・配送完了・変更中は割り当てない。すでに同じ新しい経路版を指していれば何もしない（再配信の冪等）。
     *
     * @param routingCaseNumber 案件番号の表記
     * @param previousRouteVersionNo 差し替え前の経路版番号
     * @param routeVersionNo 新しい経路版番号
     * @param confirmedBy 新しい予約版の確定者（新しい経路版を確定した経路設計者の利用者 ID）
     * @param committedAt 新しい予約版の確定の時刻（新しい経路版の確定時刻）
     * @return 割り当てた予約か、何もしなかった、割り当てない理由
     */
    public RouteReassignmentChange reassignRoute(
            String routingCaseNumber,
            int previousRouteVersionNo,
            int routeVersionNo,
            UUID confirmedBy,
            UtcInstant committedAt,
            boolean amendmentTriggered) {
        Objects.requireNonNull(routingCaseNumber, "routingCaseNumber");
        Objects.requireNonNull(confirmedBy, "confirmedBy");
        Objects.requireNonNull(committedAt, "committedAt");
        Optional<RouteReassignmentRefusal> refusal = routeReassignmentRefusal();
        if (refusal.isPresent()) {
            return new RouteReassignmentChange.Refused(refusal.get());
        }
        BookingTerms agreedTerms = agreedVersion().terms();
        if (!agreedTerms.routingCaseNumber().equals(routingCaseNumber)) {
            return new RouteReassignmentChange.Refused(RouteReassignmentRefusal.PREVIOUS_VERSION_MISMATCH);
        }
        if (amendmentTriggered && status != BookingStatus.AMENDING && agreedTerms.routeVersionNo() != routeVersionNo) {
            // 変更の承認による再設計の確定は、変更中の予約だけが受ける。取りやめた後に届いたものを入れない（D-199 の Q-2）
            return new RouteReassignmentChange.Refused(RouteReassignmentRefusal.AMENDMENT_NOT_PENDING);
        }
        if (status == BookingStatus.AMENDING) {
            return reassignRouteDuringAmendment(previousRouteVersionNo, routeVersionNo);
        }
        if (agreedTerms.routeVersionNo() == routeVersionNo) {
            return new RouteReassignmentChange.Unchanged();
        }
        if (agreedTerms.routeVersionNo() != previousRouteVersionNo) {
            return new RouteReassignmentChange.Refused(RouteReassignmentRefusal.PREVIOUS_VERSION_MISMATCH);
        }
        BookingVersion reassigned = new BookingVersion(
                currentVersion().versionNo() + 1,
                agreedTerms.withRouteVersionNo(routeVersionNo),
                confirmedBy,
                committedAt);
        return new RouteReassignmentChange.Changed(withVersion(reassigned, status));
    }

    private Optional<RouteReassignmentRefusal> routeReassignmentRefusal() {
        return switch (status) {
            case CONFIRMED, IN_TRANSIT -> Optional.empty();
            case CANCELLED -> Optional.of(RouteReassignmentRefusal.BOOKING_CANCELLED);
            case COMPLETED -> Optional.of(RouteReassignmentRefusal.BOOKING_COMPLETED);
            case AMENDING ->
                approvedImpact().filter(AmendmentImpact::routeAffected).isPresent()
                        ? Optional.empty()
                        : Optional.of(RouteReassignmentRefusal.BOOKING_UNDER_AMENDMENT);
        };
    }

    /**
     * 変更中の予約に、再設計で確定した新しい経路版を割り当てる（Bolt 99-1）。予約版は追記専用なので、確定していない版を足す（確定は
     * {@link #confirmAmendment} が、その内容を確定した版として足す）。差し替え前の経路版は、現在の合意の経路版か、最新の版の経路版と一致する
     * ときだけ受ける。最新の版がすでに同じ経路版なら何もしない（再配信の冪等）。
     */
    private RouteReassignmentChange reassignRouteDuringAmendment(int previousRouteVersionNo, int routeVersionNo) {
        int latestRoute = currentVersion().terms().routeVersionNo();
        if (latestRoute == routeVersionNo) {
            return new RouteReassignmentChange.Unchanged();
        }
        if (agreedVersion().terms().routeVersionNo() != previousRouteVersionNo
                && latestRoute != previousRouteVersionNo) {
            return new RouteReassignmentChange.Refused(RouteReassignmentRefusal.PREVIOUS_VERSION_MISMATCH);
        }
        BookingVersion pending = BookingVersion.underAmendment(
                currentVersion().versionNo() + 1, currentVersion().terms().withRouteVersionNo(routeVersionNo));
        return new RouteReassignmentChange.Changed(withVersion(pending, status));
    }

    /**
     * 変更中の予約に、料金の再見積りで荷主が再承認した見積りを割り当てる（US-05 AC4、B-INV-08。Bolt 100-2）。予約版は追記専用なので、
     * 見積りと荷主承認者を新しい見積りに変えた、確定していない版を足す（確定は {@link #confirmAmendment} が足す）。承認した変更が料金に
     * 影響し、最新の版がまだ現在の合意の見積りを指しているときだけ受ける。最新の版がすでに同じ見積りを指しているか、再配信が現在の合意の
     * 見積りそのものなら何もしない（DE-04 の冪等）。経路の対応と前後しても、足す版は最新の版の写しなので互いを消さない。
     *
     * @param quotationId 荷主が再承認した見積りの ID
     * @param approvedBy 再承認した荷主担当者の利用者 ID
     * @return 割り当てた予約か、何もしなかった、割り当てない理由
     */
    public QuotationReassignmentChange assignReapprovedQuotation(UUID quotationId, UUID approvedBy) {
        Objects.requireNonNull(quotationId, "quotationId");
        Objects.requireNonNull(approvedBy, "approvedBy");
        if (status != BookingStatus.AMENDING) {
            return new QuotationReassignmentChange.Refused(QuotationReassignmentRefusal.NOT_UNDER_AMENDMENT);
        }
        if (quotationId.equals(currentVersion().terms().quotationId())
                || quotationId.equals(agreedVersion().terms().quotationId())) {
            return new QuotationReassignmentChange.Unchanged();
        }
        if (!approvedImpact().filter(AmendmentImpact::priceAffected).isPresent()) {
            return new QuotationReassignmentChange.Refused(QuotationReassignmentRefusal.PRICE_NOT_AFFECTED);
        }
        BookingVersion pending = BookingVersion.underAmendment(
                currentVersion().versionNo() + 1,
                currentVersion().terms().withReapprovedQuotation(quotationId, approvedBy));
        return new QuotationReassignmentChange.Changed(withVersion(pending, status));
    }

    /** 版を末尾に足した版の一覧（予約版は追記専用）。 */
    private List<BookingVersion> versionsWith(BookingVersion version) {
        return Stream.concat(versions.stream(), Stream.of(version)).toList();
    }

    /** 版を足し、予約の状態を {@code newStatus} にした予約（版以外は同じ）。 */
    private Booking withVersion(BookingVersion version, BookingStatus newStatus) {
        return new Booking(
                id,
                trackingNumber,
                newStatus,
                transportPhase,
                versionsWith(version),
                aggregateVersion,
                amendmentRequests);
    }

    /**
     * 料金に影響する変更の再見積りを依頼できない理由（できるなら空）。変更中で、料金の対応がまだ済んでいなくて、経路にも影響する変更は
     * 経路の対応が先に済んでいるときだけ依頼できる（再見積りは割り当てた経路を引き継ぐので、経路が再設計の途中だと引き継げない）。
     */
    public Optional<AmendmentRequoteRefusal> requoteRefusal() {
        Optional<AmendmentImpact> outstanding = outstandingImpact();
        if (outstanding.isEmpty()) {
            return Optional.of(AmendmentRequoteRefusal.NOT_UNDER_AMENDMENT);
        }
        if (!outstanding.get().priceAffected()) {
            return Optional.of(AmendmentRequoteRefusal.NO_PRICE_REQUOTE_NEEDED);
        }
        if (outstanding.get().routeAffected()) {
            return Optional.of(AmendmentRequoteRefusal.ROUTE_NOT_RESOLVED);
        }
        return Optional.empty();
    }

    /** 現在の合意の予約版が指す見積りの ID（再見積りで置き換える見積り）。 */
    public UUID agreedQuotationId() {
        return agreedVersion().terms().quotationId();
    }

    /**
     * 変更中の予約を確定済みに戻す（US-05 AC4、B-INV-01・08。Bolt 99-1・100-2）。経路に影響する変更で、再設計で確定した経路版を受けた
     * （最新の版の経路版が現在の合意と違う）ときだけ、最新の版の内容を確定した版として足し、確定済みにする。料金に影響する変更は、
     * 再見積りと荷主の再承認を受けた版（{@link #assignReapprovedQuotation}）が済むまで確定できない。確定する営業が条件確認の担い手で、見積り・荷主の承認・貨物は変更で変わらない。
     *
     * @param confirmedBy 確定する営業担当者の利用者 ID
     * @param committedAt 確定の時刻（commit 時刻）
     * @return 確定した予約か、確定しない理由
     */
    public AmendmentConfirmationResult confirmAmendment(UUID confirmedBy, UtcInstant committedAt) {
        Objects.requireNonNull(confirmedBy, "confirmedBy");
        Objects.requireNonNull(committedAt, "committedAt");
        if (status != BookingStatus.AMENDING) {
            return new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.NOT_UNDER_AMENDMENT);
        }
        AmendmentImpact outstanding = outstandingImpact().orElseThrow();
        if (outstanding.priceAffected()) {
            return new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.PRICE_NOT_RESOLVED);
        }
        if (outstanding.routeAffected()) {
            return new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.ROUTE_NOT_RESOLVED);
        }
        BookingVersion confirmed = new BookingVersion(
                currentVersion().versionNo() + 1, currentVersion().terms(), confirmedBy, committedAt);
        return new AmendmentConfirmationResult.Confirmed(withVersion(confirmed, statusAfterAmendment()));
    }

    /**
     * 変更中の予約を、変更前の合意のまま確定済みに戻す（US-05 AC4 の取りやめ。Bolt 101-1、D-195）。予約版は追記専用で、確定していない版は
     * 消せず、{@link #currentVersion()} は版の最後の 1 件を返すので、現在の合意の版の写しを、取りやめを確定した版として足す（条件は変更前と
     * 同じで、版番号は進む）。変更の申請の記録は書き換えない（承認済みのまま）。理由は保存しない。
     *
     * @param cancelledBy 取りやめる営業担当者の利用者 ID（確定した版の確定者）
     * @param committedAt 取りやめの時刻（commit 時刻）
     * @return 取りやめた予約か、取りやめない理由
     */
    public AmendmentCancellationResult cancelAmendment(UUID cancelledBy, UtcInstant committedAt) {
        Objects.requireNonNull(cancelledBy, "cancelledBy");
        Objects.requireNonNull(committedAt, "committedAt");
        if (status != BookingStatus.AMENDING) {
            return new AmendmentCancellationResult.Refused(AmendmentCancellationRefusal.NOT_UNDER_AMENDMENT);
        }
        BookingVersion restored = new BookingVersion(
                currentVersion().versionNo() + 1, agreedVersion().terms(), cancelledBy, committedAt);
        return new AmendmentCancellationResult.Cancelled(withVersion(restored, statusAfterAmendment()));
    }

    /**
     * 変更中の予約で、まだ済んでいない影響。経路の影響は、最新の版が新しい経路版を指したら済み、料金の影響は、最新の版が新しい見積りを指したら済む（版を書き換えず、経路版番号・見積り ID の違いで導く）。
     * 変更中でなければ空。
     */
    public Optional<AmendmentImpact> outstandingImpact() {
        if (status != BookingStatus.AMENDING) {
            return Optional.empty();
        }
        AmendmentImpact impact = approvedImpact().orElse(AmendmentImpact.NONE);
        boolean routeResolved = currentVersion().terms().routeVersionNo()
                != agreedVersion().terms().routeVersionNo();
        boolean priceResolved = !currentVersion()
                .terms()
                .quotationId()
                .equals(agreedVersion().terms().quotationId());
        return Optional.of(new AmendmentImpact(
                impact.priceAffected() && !priceResolved, impact.routeAffected() && !routeResolved));
    }

    /** 変更中で、承認した変更が経路に影響するか。真なら、再設計で確定した新しい経路版を保留の版として受ける（D-204。Bolt 118-1）。 */
    public boolean amendmentAffectsRoute() {
        return status == BookingStatus.AMENDING
                && approvedImpact().filter(AmendmentImpact::routeAffected).isPresent();
    }

    /**
     * 直近に承認した変更の申請が経路に影響するとき、その申請（変更中の予約だけ。D-200。Bolt 122）。経路設計の画面に、荷主が何を求めたかを示すために使う。
     * 変更中でなければ、直近に承認した変更が料金だけに影響するなら、空（前の変更の申請を、いまの申請として返さない。Bolt 124）。
     */
    public Optional<AmendmentRequest> routeAffectingAmendmentRequest() {
        if (status != BookingStatus.AMENDING) {
            return Optional.empty();
        }
        return latestApprovedChange().filter(request -> impactOf(request).routeAffected());
    }

    /** 直近に承認した変更の、影響のある示し（変更中の予約の変更）。なければ空。 */
    private Optional<AmendmentImpact> approvedImpact() {
        return latestApprovedChange().map(Booking::impactOf);
    }

    /** 影響のある変更として承認した、直近の申請。「承認した変更」の選び方はここだけにする（Bolt 124）。 */
    private Optional<AmendmentRequest> latestApprovedChange() {
        return amendmentRequests.reversed().stream()
                .filter(request -> request.kind() == AmendmentKind.CHANGE
                        && request.status() == AmendmentStatus.APPROVED
                        && request.decision()
                                .flatMap(AmendmentDecision::impact)
                                .filter(AmendmentImpact::any)
                                .isPresent())
                .findFirst();
    }

    /** 判断が示した影響。影響のある変更として承認した申請だけに使う。 */
    private static AmendmentImpact impactOf(AmendmentRequest request) {
        return request.decision().flatMap(AmendmentDecision::impact).orElse(AmendmentImpact.NONE);
    }

    /**
     * 承認した変更の結果（確定・取りやめ）。承認した、影響のある変更の申請について、判断の後に最初に足された確定した版から導く。確定は、確定していない版の
     * 次の確定した版。取りやめは、直前の確定した版と見積り・経路版が同じ確定した版（監査の記録の SQL、BookingEvidenceMapper.xml と同じ規則。D-201。
     * Bolt 120）。変更中のあいだ、承認した変更でない申請、影響のない変更には結果がない。経路の再設計の確定が足す確定した版（前の版も確定済み）は、どちらにも
     * 当たらないので結果にしない。
     *
     * @param request 申請
     * @return 変更の結果。まだ結果がなければ空
     */
    public Optional<AmendmentOutcome> outcomeOf(AmendmentRequest request) {
        Optional<AmendmentDecision> decision = request.decision()
                .filter(each -> request.kind() == AmendmentKind.CHANGE
                        && request.status() == AmendmentStatus.APPROVED
                        && each.impact().filter(AmendmentImpact::any).isPresent());
        if (decision.isEmpty()) {
            return Optional.empty();
        }
        Instant decidedAt = decision.get().decidedAt().instant();
        BookingVersion previousAgreed = null;
        for (int i = 0; i < versions.size(); i++) {
            BookingVersion version = versions.get(i);
            if (!version.agreed()) {
                continue;
            }
            if (previousAgreed != null && !version.committedAt().instant().isBefore(decidedAt)) {
                Optional<AmendmentOutcome> outcome = outcomeOfVersion(i, previousAgreed);
                if (outcome.isPresent()) {
                    return outcome;
                }
            }
            previousAgreed = version;
        }
        return Optional.empty();
    }

    private Optional<AmendmentOutcome> outcomeOfVersion(int index, BookingVersion previousAgreed) {
        BookingVersion version = versions.get(index);
        boolean sameTerms =
                version.terms().quotationId().equals(previousAgreed.terms().quotationId())
                        && version.terms().routeVersionNo()
                                == previousAgreed.terms().routeVersionNo();
        if (sameTerms) {
            return Optional.of(new AmendmentOutcome.Cancelled(version.committedAt()));
        }
        return versions.get(index - 1).agreed()
                ? Optional.empty()
                : Optional.of(new AmendmentOutcome.Confirmed(version.versionNo()));
    }

    /** 現在の合意の予約版（確定した版のうち予約版番号がいちばん大きいもの）。 */
    public BookingVersion agreedVersion() {
        return versions.reversed().stream()
                .filter(BookingVersion::agreed)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("確定した予約版がありません: " + id.value()));
    }

    /** 判断の入力。 */
    private record Decision(UUID decidedBy, UtcInstant decidedAt, String note, Optional<AmendmentImpact> impact) {}

    /**
     * 申請を却下する（US-05 AC5。Bolt 65）。予約の状態は変えないので、集荷の後に残った申請も却下できる。
     */
    public AmendmentDecisionResult rejectAmendment(int requestNo, UUID decidedBy, UtcInstant decidedAt, String note) {
        AmendmentRequest request = amendmentRequest(requestNo);
        if (request.status() != AmendmentStatus.PENDING) {
            return refusedDecision(AmendmentDecisionRejection.ALREADY_DECIDED);
        }
        return decide(
                request,
                AmendmentStatus.REJECTED,
                status,
                versions,
                new Decision(decidedBy, decidedAt, note, Optional.empty()));
    }

    private AmendmentDecisionResult decide(
            AmendmentRequest request,
            AmendmentStatus decidedStatus,
            BookingStatus newStatus,
            List<BookingVersion> newVersions,
            Decision decision) {
        String stripped = decision.note().strip();
        if (stripped.isEmpty()) {
            return refusedDecision(AmendmentDecisionRejection.NOTE_REQUIRED);
        }
        if (stripped.codePointCount(0, stripped.length()) > MAX_DECISION_NOTE_LENGTH) {
            return refusedDecision(AmendmentDecisionRejection.NOTE_TOO_LONG);
        }
        AmendmentRequest decided = request.decided(
                decidedStatus,
                new AmendmentDecision(decision.decidedBy(), decision.decidedAt(), stripped, decision.impact()));
        return new AmendmentDecisionResult.Decided(
                new Booking(
                        id,
                        trackingNumber,
                        newStatus,
                        transportPhase,
                        newVersions,
                        aggregateVersion,
                        replacing(decided)),
                decided);
    }

    private static AmendmentDecisionResult refusedDecision(AmendmentDecisionRejection rejection) {
        return new AmendmentDecisionResult.Refused(rejection);
    }

    private AmendmentRequest amendmentRequest(int requestNo) {
        return findAmendmentRequest(requestNo)
                .orElseThrow(() -> new IllegalArgumentException("申請がありません: " + requestNo));
    }

    /** 申請番号の申請。なければ空。 */
    public Optional<AmendmentRequest> findAmendmentRequest(int requestNo) {
        return amendmentRequests.stream()
                .filter(request -> request.requestNo() == requestNo)
                .findFirst();
    }

    /** 変更・取消申請（申請番号の順）。 */
    public List<AmendmentRequest> amendmentRequests() {
        return List.copyOf(amendmentRequests);
    }

    /**
     * 集荷実績の採用を記録する（DE-09 の通知。BR-04。Bolt 39g2）。確定・集荷前の予約を輸送中・集荷後に進める。輸送中・完了なら記録済み（段を戻さない。
     * 後から届いた古い通知を無視して B-INV-12 の版の比べに代える）。取消済み・申請中は記録しない（【業務の判断】(am)）。
     *
     * @return 記録の結果。進めた予約の版は変えない（リポジトリが保存のときに増やす）
     */
    public TransportPhaseChange recordPickup() {
        return switch (status) {
            case CONFIRMED -> changedTo(BookingStatus.IN_TRANSIT, TransportPhase.AFTER_PICKUP);
            case IN_TRANSIT, COMPLETED -> new TransportPhaseChange.Unchanged();
            case CANCELLED -> new TransportPhaseChange.Refused(TransportPhaseRefusal.BOOKING_CANCELLED);
            case AMENDING ->
                transportPhase == TransportPhase.BEFORE_PICKUP
                        ? changedTo(BookingStatus.AMENDING, TransportPhase.AFTER_PICKUP)
                        : new TransportPhaseChange.Unchanged();
        };
    }

    /**
     * 引渡しを記録する（DE-10 の通知。Bolt 39g2）。確定または輸送中の予約を完了・完了に進める（確定から直接進めるのは、集荷の通知より先に届いたとき
     * か、集荷を採用しないまま引渡しを採用したとき）。完了なら記録済み。取消済み・申請中は記録しない（【業務の判断】(am)）。
     *
     * @return 記録の結果。進めた予約の版は変えない（リポジトリが保存のときに増やす）
     */
    public TransportPhaseChange recordDelivery() {
        return switch (status) {
            case CONFIRMED, IN_TRANSIT -> changedTo(BookingStatus.COMPLETED, TransportPhase.COMPLETED);
            case COMPLETED -> new TransportPhaseChange.Unchanged();
            case CANCELLED -> new TransportPhaseChange.Refused(TransportPhaseRefusal.BOOKING_CANCELLED);
            case AMENDING ->
                transportPhase == TransportPhase.COMPLETED
                        ? new TransportPhaseChange.Unchanged()
                        : changedTo(BookingStatus.AMENDING, TransportPhase.COMPLETED);
        };
    }

    /** 変更を確定・取りやめて確定済みに戻るときの状態。変更中に届いた集荷・引渡しの段（CP-5）から、確定済み・輸送中・完了を導く。 */
    private BookingStatus statusAfterAmendment() {
        return switch (transportPhase) {
            case BEFORE_PICKUP -> BookingStatus.CONFIRMED;
            case AFTER_PICKUP -> BookingStatus.IN_TRANSIT;
            case COMPLETED -> BookingStatus.COMPLETED;
        };
    }

    private TransportPhaseChange changedTo(BookingStatus newStatus, TransportPhase newPhase) {
        return new TransportPhaseChange.Changed(
                new Booking(id, trackingNumber, newStatus, newPhase, versions, aggregateVersion, amendmentRequests));
    }

    public BookingId id() {
        return id;
    }

    public TrackingNumber trackingNumber() {
        return trackingNumber;
    }

    public BookingStatus status() {
        return status;
    }

    public TransportPhase transportPhase() {
        return transportPhase;
    }

    /** 予約版（予約版番号の順）。 */
    public List<BookingVersion> versions() {
        return List.copyOf(versions);
    }

    /** 現在の予約版（予約版番号がいちばん大きいもの）。 */
    public BookingVersion currentVersion() {
        return versions.getLast();
    }

    /** 業務番号の表記（予約版が変わっても変わらない。R-31）。 */
    public String transportRequestNumber() {
        return versions.getFirst().terms().transportRequestNumber();
    }

    /** 見積り番号（業務番号と見積り番号で同じ見積りの予約を引く。Bolt 24）。 */
    public int quotationNo() {
        return versions.getFirst().terms().quotationNo();
    }

    /** 荷主企業 ID。 */
    public CompanyId shipperCompanyId() {
        return versions.getFirst().terms().shipperCompanyId();
    }

    /** 荷受人企業 ID（US-19 の荷受人の招待が、予約の荷受人と一致するかを確かめるために使う）。分からない予約なら空。 */
    public Optional<CompanyId> consigneeCompanyId() {
        return Optional.ofNullable(versions.getFirst().terms().consigneeCompanyId());
    }

    /** 集約の版（楽観ロック）。 */
    public long aggregateVersion() {
        return aggregateVersion;
    }
}
