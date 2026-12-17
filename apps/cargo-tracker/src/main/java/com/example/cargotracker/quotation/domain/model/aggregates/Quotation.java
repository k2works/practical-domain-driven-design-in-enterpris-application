package com.example.cargotracker.quotation.domain.model.aggregates;

import com.example.cargotracker.quotation.domain.events.QuotationApprovedByShipper;
import com.example.cargotracker.quotation.domain.events.QuotationConsultationRequested;
import com.example.cargotracker.quotation.domain.events.QuotationDeclined;
import com.example.cargotracker.quotation.domain.events.QuotationPresented;
import com.example.cargotracker.quotation.domain.events.QuotationPresentedForReapproval;
import com.example.cargotracker.quotation.domain.events.QuotationRouteAssigned;
import com.example.cargotracker.quotation.domain.events.QuotationRouteReplaced;
import com.example.cargotracker.quotation.domain.events.RouteDesignRequested;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRoute;
import com.example.cargotracker.quotation.domain.model.valueobjects.PricingBasis;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationExpiry;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationInput;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationViolations;
import com.example.cargotracker.quotation.domain.model.valueobjects.RouteAssignmentResult;
import com.example.cargotracker.quotation.domain.model.valueobjects.RoutePolicy;
import com.example.cargotracker.quotation.domain.model.valueobjects.RouteRedesignMarkResult;
import com.example.cargotracker.quotation.domain.model.valueobjects.RouteReplacementResult;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipperApproval;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.shared.annotation.ddd.AggregateRoot;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 見積り。審査済みの輸送要求版に対する料金根拠・有効期限・経路方針の提示（US-03。集約ルート）。
 * 作成中 → 承認待ち（算出する。Q-INV-05・17）→ 提示済み（社内承認して提示する。DE-03）→ 詳細設計依頼済み（荷主が詳細経路設計へ
 * 進むと回答する。DE-16。Bolt 12）→ 荷主承認待ち（経路設計が確定した経路版を割り当てる。DE-21）→ 承認済み（荷主が承認する。DE-04。
 * Bolt 20）の順に進む。
 * 承認待ち・提示済みの見積りは、再見積りで置換済み（有効期限を過ぎていれば失効）になる（Q-INV-07。Bolt 11）。荷主の承認の後に
 * 有効期限を過ぎた承認済みの見積りも、再見積りで失効になる。そのとき新しい見積りは経路・荷主の回答・経路方針を引き継ぎ、承認待ちから
 * 社内承認して提示すると荷主承認待ちに直行する（D-85。Bolt 35b）。
 * 失効は状態を書き換えずに判定時刻で決める（{@link #isExpiredAt}）。
 *
 * <p>輸送要求と別の集約にする理由は、見積りが版ごとに複数作られ（置換）、有効期限で単独に失効するため
 * （ドメインモデル「見積りを輸送要求の中に入れない理由」）。輸送要求の状態は DE-03 を受けて別のトランザクションで変える。
 */
@AggregateRoot
public final class Quotation {

    private static final long INITIAL_AGGREGATE_VERSION = 0;

    private final QuotationId id;
    private final TransportRequestId transportRequestId;
    private final int quotationNo;
    private final int transportRequestVersionNo;
    private final long aggregateVersion;
    private final List<Object> domainEvents = new ArrayList<>();
    private boolean assignedRouteLegsReplaced;

    /** 通知の宛先（荷主企業と業務番号）。保存しない。提示・経路の割当てのイベントに載せる（荷主への通知。W9 の Bolt 43-1）。渡さなければイベントは持たない。 */
    private CompanyId notifyCompany;

    private String notifyRequestNumber;
    private QuotationStatus status;
    private PricingBasis pricingBasis;
    private QuotationExpiry expiry;
    private RoutePolicy routePolicy;
    private UserId approvedBy;
    private UtcInstant presentedAt;
    private QuotationId replacedBy;
    private UserId respondedBy;
    private UtcInstant respondedAt;
    private AssignedRoute assignedRoute;
    private ShipperApproval shipperApproval;

    /** 荷主の辞退の理由（辞退していなければ null。辞退は失効として記録する。US-24 AC2。W9 の Bolt 46）。 */
    private String declineReason;

    @SuppressWarnings("java:S107") // 保存されている状態から組み立てるため、集約の値をすべて受け取る
    private Quotation(
            QuotationId id,
            TransportRequestId transportRequestId,
            int quotationNo,
            int transportRequestVersionNo,
            QuotationStatus status,
            PricingBasis pricingBasis,
            QuotationExpiry expiry,
            RoutePolicy routePolicy,
            UserId approvedBy,
            UtcInstant presentedAt,
            QuotationId replacedBy,
            UserId respondedBy,
            UtcInstant respondedAt,
            AssignedRoute assignedRoute,
            ShipperApproval shipperApproval,
            long aggregateVersion) {
        this.id = Objects.requireNonNull(id, "id");
        this.transportRequestId = Objects.requireNonNull(transportRequestId, "transportRequestId");
        if (quotationNo < 1 || transportRequestVersionNo < 1) {
            throw new IllegalArgumentException("見積り番号と版番号は 1 以上です: " + quotationNo + "、" + transportRequestVersionNo);
        }
        this.quotationNo = quotationNo;
        this.transportRequestVersionNo = transportRequestVersionNo;
        this.status = Objects.requireNonNull(status, "status");
        this.pricingBasis = pricingBasis;
        this.expiry = expiry;
        this.routePolicy = routePolicy;
        this.approvedBy = approvedBy;
        this.presentedAt = presentedAt;
        this.replacedBy = replacedBy;
        this.respondedBy = respondedBy;
        this.respondedAt = respondedAt;
        this.assignedRoute = assignedRoute;
        this.shipperApproval = shipperApproval;
        this.aggregateVersion = aggregateVersion;
    }

    /**
     * 見積りを作る（作成中）。見積りを作れるか（Q-INV-18）は、輸送要求とほかの見積りを読むアプリケーションサービスが確かめる。
     *
     * @param transportRequestVersionNo 見積りの対象の輸送要求の版番号（現在の版）
     * @param quotationNo 見積り番号（輸送要求の中で 1 から）
     */
    public static Quotation create(
            QuotationId id, TransportRequestId transportRequestId, int transportRequestVersionNo, int quotationNo) {
        return new Quotation(
                id,
                transportRequestId,
                quotationNo,
                transportRequestVersionNo,
                QuotationStatus.DRAFT,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                INITIAL_AGGREGATE_VERSION);
    }

    /** 辞退の理由の最大の文字数（US-24 AC2。W9 の Bolt 46）。 */
    public static final int DECLINE_REASON_MAX_LENGTH = 500;

    private static final String RESPONDENT = "respondent";
    private static final String ROUTE = "route";

    /** 相談内容の最大の文字数（US-24 AC3。W9 の Bolt 46-1）。 */
    public static final int CONSULTATION_MAX_LENGTH = 500;

    /** 保存されている状態から見積りを組み立てる（リポジトリが使う）。イベントは生成しない。値のない項目は null。 */
    @SuppressWarnings("java:S107") // 保存されている状態から組み立てるため、集約の値をすべて受け取る
    public static Quotation reconstitute(
            QuotationId id,
            TransportRequestId transportRequestId,
            int quotationNo,
            int transportRequestVersionNo,
            QuotationStatus status,
            PricingBasis pricingBasis,
            QuotationExpiry expiry,
            RoutePolicy routePolicy,
            UserId approvedBy,
            UtcInstant presentedAt,
            QuotationId replacedBy,
            UserId respondedBy,
            UtcInstant respondedAt,
            AssignedRoute assignedRoute,
            ShipperApproval shipperApproval,
            long aggregateVersion) {
        return new Quotation(
                id,
                transportRequestId,
                quotationNo,
                transportRequestVersionNo,
                status,
                pricingBasis,
                expiry,
                routePolicy,
                approvedBy,
                presentedAt,
                replacedBy,
                respondedBy,
                respondedAt,
                assignedRoute,
                shipperApproval,
                aggregateVersion);
    }

    /** 辞退の理由を持つ保存されている状態から見積りを組み立てる（リポジトリが使う。W9 の Bolt 46）。辞退していなければ理由は null。 */
    @SuppressWarnings("java:S107") // 保存されている状態から組み立てるため、集約の値をすべて受け取る
    public static Quotation reconstitute(
            QuotationId id,
            TransportRequestId transportRequestId,
            int quotationNo,
            int transportRequestVersionNo,
            QuotationStatus status,
            PricingBasis pricingBasis,
            QuotationExpiry expiry,
            RoutePolicy routePolicy,
            UserId approvedBy,
            UtcInstant presentedAt,
            QuotationId replacedBy,
            UserId respondedBy,
            UtcInstant respondedAt,
            AssignedRoute assignedRoute,
            ShipperApproval shipperApproval,
            String declineReason,
            long aggregateVersion) {
        Quotation quotation = reconstitute(
                id,
                transportRequestId,
                quotationNo,
                transportRequestVersionNo,
                status,
                pricingBasis,
                expiry,
                routePolicy,
                approvedBy,
                presentedAt,
                replacedBy,
                respondedBy,
                respondedAt,
                assignedRoute,
                shipperApproval,
                aggregateVersion);
        quotation.declineReason = declineReason;
        return quotation;
    }

    /**
     * 算出する（作成中 → 承認待ち）。入力を算出の時刻で検証し（Q-INV-05・17）、違反があれば作成中のまま違反を返す。
     *
     * @return 違反（算出したら空）
     * @throws IllegalStateException 作成中でない（算出し直しは入れていない）
     */
    public Optional<QuotationViolations> calculate(QuotationInput input, UtcInstant calculatedAt) {
        if (status != QuotationStatus.DRAFT) {
            throw new IllegalStateException("作成中でない見積りは算出できません: " + status);
        }
        return switch (input.validate(calculatedAt)) {
            case QuotationInput.Invalid(QuotationViolations violations) -> Optional.of(violations);
            case QuotationInput.Valid(PricingBasis basis, QuotationExpiry validExpiry, RoutePolicy policy) -> {
                pricingBasis = basis;
                expiry = validExpiry;
                routePolicy = policy;
                status = QuotationStatus.PENDING_APPROVAL;
                yield Optional.empty();
            }
        };
    }

    /**
     * 荷主への通知の宛先を渡す（保存しない。提示と経路の割当てのイベントに荷主企業の ID と業務番号を載せる。Bolt 43-1）。呼び出しは、輸送要求を読んだ
     * アプリケーションサービスが、提示や割当ての前に行う。
     *
     * @return この見積り（続けて呼べる）
     */
    public Quotation notifying(CompanyId shipperCompanyId, String transportRequestNumber) {
        this.notifyCompany = Objects.requireNonNull(shipperCompanyId, "shipperCompanyId");
        this.notifyRequestNumber = Objects.requireNonNull(transportRequestNumber, "transportRequestNumber");
        return this;
    }

    /**
     * 社内承認して提示する（承認待ち → 提示済み）。承認者と提示時刻を記録し（KPI-01）、DE-03 を生成する。
     * 承認者はログインした営業担当者（Bolt 14 まで仮の営業担当者。2026-10-05 の決定）。
     * 置換済み・失効の見積りと、提示の時刻に有効期限を過ぎた承認待ちの見積りは提示できない（Q-INV-07。Bolt 11）。
     *
     * @return 受け付けなかった理由（受け付けたら空）
     */
    public Optional<QuotationRejection> presentInternally(UserId approver, UtcInstant at) {
        Objects.requireNonNull(approver, "approver");
        Optional<QuotationRejection> rejection = presentRejectionAt(at);
        if (rejection.isPresent()) {
            return rejection;
        }
        approvedBy = approver;
        presentedAt = at;
        // 経路を引き継いだ再見積りは、荷主の回答を経ずに荷主承認待ちにする（D-85。DE-21 は出さない。Bolt 35b）
        status = assignedRoute == null ? QuotationStatus.PRESENTED : QuotationStatus.AWAITING_SHIPPER_APPROVAL;
        domainEvents.add(new QuotationPresented(
                id.value(),
                quotationNo,
                transportRequestId.value(),
                transportRequestVersionNo,
                expiry.expiresAt(),
                routePolicy.via().stream().map(Location::unLocode).toList(),
                routePolicy.departureAt(),
                routePolicy.arrivalAt(),
                at,
                notifyCompany == null ? null : notifyCompany.value(),
                notifyRequestNumber));
        if (status == QuotationStatus.AWAITING_SHIPPER_APPROVAL) {
            // 輸送要求を予約待ちから荷主承認待ちへ戻す（D-85。Bolt 35b2。ADR-018）
            domainEvents.add(new QuotationPresentedForReapproval(
                    id.value(), quotationNo, transportRequestId.value(), transportRequestVersionNo, at));
        }
        return Optional.empty();
    }

    /**
     * 再見積りで新しい見積りに置き換える（承認待ち・提示済み → 置換済み）。置き換える時刻に有効期限を過ぎていれば、
     * 置換済みでなく失効として記録し、置換先は持たない（2026-10-05 の決定。Bolt 11）。荷主の承認の後に失効した見積りも失効にする
     * （荷主の承認の記録は残す。D-85。Bolt 35b）。新しい見積りの作成は、同じトランザクションで
     * アプリケーションサービスが行う（Q-INV-18）。経路を持つ見積りは、引き継ぎを落とさないよう
     * {@link #requoteInto(Quotation, UtcInstant)} で置き換える（D-85。Bolt 35b レビュー）。
     *
     * @param replacement 新しい見積りの ID
     * @param at 置き換える時刻（判定時刻）
     * @return 受け付けなかった理由（{@link #requoteRejectionAt(UtcInstant)} と同じ。受け付けたら空）
     * @throws IllegalStateException 作成中の見積り（算出の前の見積りは保存されない）、または経路を持つ見積り
     */
    public Optional<QuotationRejection> replaceWith(QuotationId replacement, UtcInstant at) {
        Objects.requireNonNull(replacement, "replacement");
        Objects.requireNonNull(at, "at");
        Optional<QuotationRejection> rejection = requoteRejectionAt(at);
        if (rejection.isPresent()) {
            return rejection;
        }
        requireSaved();
        if (assignedRoute != null) {
            throw new IllegalStateException("経路を持つ見積りは新しい見積りへ引き継いで置き換えます: " + id);
        }
        retire(replacement, at);
        return Optional.empty();
    }

    /**
     * 再見積りする（D-85、Q-INV-07・18。Bolt 35b レビュー）。判定時刻に再見積りできるなら、経路を持つ旧版の経路・荷主の詳細経路設計の
     * 回答・経路方針を新しい見積りに引き継ぎ（入力の経路方針は使わない）、旧版を置換済みか失効にする。判定・引き継ぎ・置き換えを
     * 1 つの操作にして、呼び手の順序に頼らない。新しい見積りは社内承認して提示すると荷主承認待ちに直行する（経路設計者の作業を
     * 繰り返さない）。
     *
     * @param replacement 同じ輸送要求の同じ版で算出した、承認待ちの新しい見積り
     * @param at 再見積りの時刻（判定時刻）
     * @return 受け付けなかった理由（{@link #requoteRejectionAt(UtcInstant)} と同じ。受け付けたら空で、どちらも変えない）
     * @throws IllegalArgumentException 別の輸送要求か別の版の新しい見積り（呼び手の誤り）
     * @throws IllegalStateException 作成中の旧版、または承認待ちでない新しい見積り
     */
    public Optional<QuotationRejection> requoteInto(Quotation replacement, UtcInstant at) {
        Objects.requireNonNull(replacement, "replacement");
        Objects.requireNonNull(at, "at");
        Optional<QuotationRejection> rejection = requoteRejectionAt(at);
        if (rejection.isPresent()) {
            return rejection;
        }
        replaceInto(replacement, at);
        return Optional.empty();
    }

    /**
     * 予約の変更（料金に影響する）の承認を受けて、予約が合意している承認済みの見積りを再見積りする（US-05 AC4。Bolt 100-1）。通常の
     * 再見積り（{@link #requoteInto}）と違い、有効期限内の承認済みでも受け付ける（予約はすでに確定しているので、本予約の確定へ進めるための
     * 拒否はしない）。承認済みでなければ {@link QuotationRejection#NOT_APPROVED}、割り当てた経路に再設計要の印があれば
     * {@link QuotationRejection#ROUTE_REDESIGN_REQUIRED}（経路の再設計の確定を待つ）で断り、どちらも変えない。受け付けたら、経路・荷主の回答・
     * 経路方針を新しい見積りに引き継ぎ、旧版を置換済み（期限を過ぎていれば失効）にする。旧版は有効な見積りを 1 つに保つため（Q-INV-18。
     * `ux_quotation_active`）置き換わるが、読み取り専用で残り、予約は確定時の写しを持つので動きに影響しない。
     *
     * @param replacement 同じ輸送要求の同じ版で算出した、承認待ちの新しい見積り
     * @param at 再見積りの時刻
     * @return 受け付けなかった理由（受け付けたら空）
     * @throws IllegalArgumentException 別の輸送要求か別の版の新しい見積り（呼び手の誤り）
     * @throws IllegalStateException 承認待ちでない新しい見積り
     */
    public Optional<QuotationRejection> requoteForAmendmentInto(Quotation replacement, UtcInstant at) {
        Objects.requireNonNull(replacement, "replacement");
        Objects.requireNonNull(at, "at");
        if (status != QuotationStatus.APPROVED) {
            return Optional.of(QuotationRejection.NOT_APPROVED);
        }
        Optional<QuotationRejection> redesign = routeRedesignRejection();
        if (redesign.isPresent()) {
            return redesign;
        }
        replaceInto(replacement, at);
        return Optional.empty();
    }

    /**
     * 再承認が来ず、予約が合意していた見積りも新しい見積りも有効でなくなった（置換済み・失効・無効）後に、予約の変更の再見積りをやり直す
     * （US-05 AC4。Bolt 101-1、手順 (1) の結果 R-2）。元の見積りは変えず、経路・荷主の回答・経路方針だけを新しい見積りに引き継ぐ。元の
     * 見積りが最新で、ほかに有効な見積りがないことは、呼び手が確かめる（輸送要求の見積りの全体が要る）。
     *
     * @param replacement 同じ輸送要求の同じ版で算出した、承認待ちの新しい見積り
     * @return 受け付けなかった理由（受け付けたら空）。有効な状態なら {@link QuotationRejection#NOT_LAPSED}、割り当てた経路に再設計要の印が
     *     あれば {@link QuotationRejection#ROUTE_REDESIGN_REQUIRED}
     * @throws IllegalArgumentException 別の輸送要求か別の版の新しい見積り（呼び手の誤り）
     * @throws IllegalStateException 承認待ちでない新しい見積り
     */
    public Optional<QuotationRejection> requoteForAmendmentAfterLapseInto(Quotation replacement) {
        Objects.requireNonNull(replacement, "replacement");
        requireReplaceable(replacement);
        if (status.countsAsActive()) {
            return Optional.of(QuotationRejection.NOT_LAPSED);
        }
        Optional<QuotationRejection> redesign = routeRedesignRejection();
        if (redesign.isPresent()) {
            return redesign;
        }
        inheritInto(replacement);
        return Optional.empty();
    }

    /**
     * 予約の変更の取りやめで、再見積りで作った新しい見積りを無効にする（US-05 AC4。Bolt 101-1、手順 (1) の結果 R-4）。荷主承認待ちなら
     * もう承認できず、承認済みでも予約が使えない。1 つの輸送要求に 1 つだけの見積りに数える状態だけを変える（{@link #voidByTermsRevision}
     * と同じ）。経路・回答・承認の記録は残す。
     *
     * @return 状態を変えたら true
     */
    public boolean voidByAmendmentCancellation() {
        return voidByTermsRevision();
    }

    /** 新しい見積りに経路・荷主の回答・経路方針を引き継ぎ、旧版を置き換える（判定は呼び手が済ませる）。 */
    private void replaceInto(Quotation replacement, UtcInstant at) {
        requireSaved();
        requireReplaceable(replacement);
        inheritInto(replacement);
        retire(replacement.id, at);
    }

    private void requireReplaceable(Quotation replacement) {
        if (!replacement.transportRequestId.equals(transportRequestId)
                || replacement.transportRequestVersionNo != transportRequestVersionNo) {
            throw new IllegalArgumentException("別の輸送要求か別の版の見積りには置き換えられません: " + replacement.id);
        }
        if (replacement.status != QuotationStatus.PENDING_APPROVAL) {
            throw new IllegalStateException("承認待ちの見積りだけに置き換えられます: " + replacement.id);
        }
    }

    private void inheritInto(Quotation replacement) {
        if (assignedRoute != null) {
            replacement.assignedRoute = assignedRoute;
            replacement.respondedBy = respondedBy;
            replacement.respondedAt = respondedAt;
            replacement.routePolicy = routePolicy;
        }
    }

    /**
     * 荷主が本予約の前に輸送条件を変更したので、旧版の見積りを無効にする（US-05 AC1。Bolt 62）。1 つの輸送要求に 1 つだけの見積りに
     * 数える状態（作成中から承認済みまで。判定時刻で失効していても状態が残るものを含む）だけを変える。残すと旧版を承認でき、新しい版の
     * 見積りを作れない（Q-INV-18）。経路・回答・承認の記録は残す。
     *
     * @return 状態を変えたら true
     */
    public boolean voidByTermsRevision() {
        if (!status.countsAsActive()) {
            return false;
        }
        status = QuotationStatus.VOIDED;
        return true;
    }

    private void requireSaved() {
        if (status == QuotationStatus.DRAFT) {
            throw new IllegalStateException("作成中の見積りは置換できません: " + id);
        }
    }

    /** 置換済みにする。置き換える時刻に有効期限を過ぎていれば失効にし、置換先を持たない。 */
    private void retire(QuotationId replacement, UtcInstant at) {
        if (isExpiredAt(at)) {
            status = QuotationStatus.EXPIRED;
        } else {
            status = QuotationStatus.REPLACED;
            replacedBy = replacement;
        }
    }

    /**
     * 荷主が詳細経路設計へ進むと回答する（提示済み → 詳細設計依頼済み。US-24 AC1、Q-INV-09）。回答者と回答時刻を記録し、
     * DE-16 を生成する。回答者は、認証（US-18）ができるまで仮の荷主の利用者（2026-10-06 の決定。Bolt 12）。
     *
     * @param respondent 回答した荷主担当者
     * @param at 回答時刻（判定時刻）
     * @return 受け付けなかった理由（受け付けたら空）
     */
    public Optional<QuotationRejection> requestRouteDesign(UserId respondent, UtcInstant at) {
        Objects.requireNonNull(respondent, RESPONDENT);
        Optional<QuotationRejection> rejection = responseRejectionAt(at);
        if (rejection.isPresent()) {
            return rejection;
        }
        respondedBy = respondent;
        respondedAt = at;
        status = QuotationStatus.ROUTING_REQUESTED;
        domainEvents.add(new RouteDesignRequested(
                id.value(),
                quotationNo,
                transportRequestId.value(),
                transportRequestVersionNo,
                routePolicy.via().stream().map(Location::unLocode).toList(),
                routePolicy.departureAt(),
                routePolicy.arrivalAt(),
                expiry.expiresAt(),
                respondent.value(),
                at));
        return Optional.empty();
    }

    /**
     * 荷主が理由を付けて辞退する（提示済み → 失効。US-24 AC2。W9 の Bolt 46。D-86・ADR-018 の見直し）。見積りは失効として記録し、
     * 辞退者・辞退時刻（回答者・回答時刻と同じ列）と理由を残す。DE-16（経路設計の依頼）は出さず、辞退した事実 DE-17 を出す（輸送要求を辞退で終了にするのは listener）。
     * 失効として記録するので、再見積りできない（{@link #requoteRejectionAt}）。担当営業が荷主と相談して新しい見積依頼で出し直す。
     *
     * @param respondent 辞退した荷主担当者
     * @param reason 辞退の理由（前後の空白を除き 1〜500 文字）
     * @param at 辞退時刻（判定時刻）
     * @return 受け付けなかった理由（受け付けたら空）
     * @throws IllegalArgumentException 理由が空または長すぎる
     */
    public Optional<QuotationRejection> decline(UserId respondent, String reason, UtcInstant at) {
        Objects.requireNonNull(respondent, RESPONDENT);
        Objects.requireNonNull(reason, "reason");
        String trimmed = reason.strip();
        if (trimmed.isEmpty() || trimmed.length() > DECLINE_REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("辞退の理由は 1〜" + DECLINE_REASON_MAX_LENGTH + " 文字です");
        }
        Optional<QuotationRejection> rejection = responseRejectionAt(at);
        if (rejection.isPresent()) {
            return rejection;
        }
        respondedBy = respondent;
        respondedAt = at;
        declineReason = trimmed;
        status = QuotationStatus.EXPIRED;
        // 辞退した事実（DE-17）。輸送要求を辞退で終了にするのは、これを受ける listener（W9 の Bolt 48-1。台帳 D-173）
        domainEvents.add(new QuotationDeclined(
                id.value(),
                quotationNo,
                transportRequestId.value(),
                transportRequestVersionNo,
                respondent.value(),
                trimmed,
                at));
        return Optional.empty();
    }

    /**
     * 荷主が提示済みの見積りの条件を相談する（US-24 AC3。W9 の Bolt 46-1）。見積りの状態は変えず、相談のイベントを生成するだけ。
     * 追跡のコンテキストが購読して有人案件（種類: 見積り相談）を起票する。回答できる見積り（提示済みで期限前）だけに行える。
     *
     * @param respondent 相談した荷主担当者
     * @param content 相談内容（前後の空白を除き 1〜500 文字）
     * @param shipperCompanyId 荷主企業（イベントに載せる。有人案件の荷主）
     * @param transportRequestNumber 業務番号の表記（イベントに載せる）
     * @param at 相談の時刻（判定時刻）
     * @return 受け付けなかった理由（受け付けたら空）
     * @throws IllegalArgumentException 内容が空または長すぎる
     */
    public Optional<QuotationRejection> requestConsultation(
            UserId respondent,
            String content,
            CompanyId shipperCompanyId,
            String transportRequestNumber,
            UtcInstant at) {
        Objects.requireNonNull(respondent, RESPONDENT);
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(shipperCompanyId, "shipperCompanyId");
        Objects.requireNonNull(transportRequestNumber, "transportRequestNumber");
        String trimmed = content.strip();
        if (trimmed.isEmpty() || trimmed.length() > CONSULTATION_MAX_LENGTH) {
            throw new IllegalArgumentException("相談内容は 1〜" + CONSULTATION_MAX_LENGTH + " 文字です");
        }
        Optional<QuotationRejection> rejection = responseRejectionAt(at);
        if (rejection.isPresent()) {
            return rejection;
        }
        domainEvents.add(new QuotationConsultationRequested(
                id.value(),
                quotationNo,
                transportRequestId.value(),
                transportRequestNumber,
                shipperCompanyId.value(),
                respondent.value(),
                trimmed,
                at));
        return Optional.empty();
    }

    /**
     * 判定時刻に荷主が回答できないなら、その理由（Q-INV-07・09。Bolt 12）。置換済み・失効（記録または判定時刻で）を先に見て、
     * そうでなければ状態に応じて、詳細設計依頼済み（回答済み）か提示済みでないかを返す。画面の操作の出し分けもこれを使う。
     *
     * @return 回答できない理由（回答できるなら空）
     */
    public Optional<QuotationRejection> responseRejectionAt(UtcInstant at) {
        Objects.requireNonNull(at, "at");
        Optional<QuotationRejection> retired = retiredRejection();
        if (retired.isPresent()) {
            return retired;
        }
        if (isExpiredAt(at)) {
            return Optional.of(QuotationRejection.EXPIRED);
        }
        return switch (status) {
            case PRESENTED -> Optional.empty();
            case ROUTING_REQUESTED, AWAITING_SHIPPER_APPROVAL, APPROVED ->
                Optional.of(QuotationRejection.ROUTING_REQUESTED);
            case DRAFT, PENDING_APPROVAL, EXPIRED, REPLACED, VOIDED -> Optional.of(QuotationRejection.NOT_PRESENTED);
        };
    }

    /**
     * 経路設計が確定した経路版を割り当てる（詳細設計依頼済み → 荷主承認待ち。R-INV-11、ADR-014。Bolt 20）。
     *
     * @param route 割り当てる経路（経路版の写し）
     * @param at 割当て時刻
     * @return 割当ての結果
     */
    public RouteAssignmentResult assignRoute(AssignedRoute route, UtcInstant at) {
        Objects.requireNonNull(route, ROUTE);
        Objects.requireNonNull(at, "at");
        RouteAssignmentResult result =
                switch (status) {
                    case ROUTING_REQUESTED -> RouteAssignmentResult.ASSIGNED;
                    case AWAITING_SHIPPER_APPROVAL, APPROVED ->
                        assignedRoute.isSameVersionAs(route)
                                ? RouteAssignmentResult.ALREADY_ASSIGNED
                                : RouteAssignmentResult.ANOTHER_ROUTE_VERSION_ASSIGNED;
                    case EXPIRED, REPLACED, VOIDED -> RouteAssignmentResult.RETIRED;
                    case DRAFT, PENDING_APPROVAL, PRESENTED -> RouteAssignmentResult.NOT_ROUTING_REQUESTED;
                };
        if (result != RouteAssignmentResult.ASSIGNED) {
            return result;
        }
        assignedRoute = route;
        status = QuotationStatus.AWAITING_SHIPPER_APPROVAL;
        domainEvents.add(new QuotationRouteAssigned(
                id.value(),
                quotationNo,
                transportRequestId.value(),
                transportRequestVersionNo,
                route.routingCaseNumber(),
                route.routeVersionNo(),
                at,
                notifyCompany == null ? null : notifyCompany.value(),
                notifyRequestNumber));
        return result;
    }

    /**
     * 再設計で確定した新しい経路版に、割り当てた経路版を差し替える（US-08 AC1、荷主の再承認。Bolt 84-1）。割り当て済みの経路版が
     * 差し替え前（{@code previousRouteVersionNo}）と一致するときだけ差し替え、再設計要の印を外す（新しい経路版の写しに置き換える）。
     * 荷主の承認が済んでいた見積りは承認を取り消して荷主承認待ちに戻る（荷主が新しい経路で承認し直す）。同じ新しい経路版の再配信は何もしない。
     *
     * @param route 差し替える新しい経路（経路版の写し）
     * @param previousRouteVersionNo 差し替え前の経路版番号（同じ案件の旧版）
     * @param at 差し替え時刻
     * @return 差し替えの結果
     */
    public RouteReplacementResult replaceRoute(AssignedRoute route, int previousRouteVersionNo, UtcInstant at) {
        Objects.requireNonNull(route, ROUTE);
        Objects.requireNonNull(at, "at");
        RouteReplacementResult result =
                switch (status) {
                    case AWAITING_SHIPPER_APPROVAL, APPROVED -> replacementOf(route, previousRouteVersionNo);
                    case EXPIRED, REPLACED, VOIDED -> RouteReplacementResult.RETIRED;
                    case DRAFT, PENDING_APPROVAL, PRESENTED, ROUTING_REQUESTED ->
                        RouteReplacementResult.NOT_REPLACEABLE;
                };
        if (result != RouteReplacementResult.REPLACED) {
            return result;
        }
        boolean approvalRevoked = status == QuotationStatus.APPROVED;
        assignedRoute = route;
        shipperApproval = null;
        status = QuotationStatus.AWAITING_SHIPPER_APPROVAL;
        assignedRouteLegsReplaced = true;
        domainEvents.add(new QuotationRouteReplaced(
                id.value(),
                quotationNo,
                transportRequestId.value(),
                transportRequestVersionNo,
                route.routingCaseNumber(),
                route.routeVersionNo(),
                previousRouteVersionNo,
                approvalRevoked,
                at));
        return result;
    }

    /**
     * 予約確定済みの見積りの経路版を、再設計で確定した新しい経路版に差し替える（US-08 AC1、Bolt 84-2 の計画 CP-842-3）。荷主の承認と
     * 承認済みの状態は残し（予約を確定した合意を戻さない）、割り当てた経路だけを新しい経路版の写しに置き換える。予約・見積り・輸送要求が
     * 同じ経路版を指すようにするための操作なので、荷主承認待ちへ戻すイベント（DE-35）は発行しない。承認済みでない見積りは差し替えない。
     *
     * @param route 差し替える新しい経路（経路版の写し）
     * @param previousRouteVersionNo 差し替え前の経路版番号（同じ案件の旧版）
     * @return 差し替えの結果
     */
    public RouteReplacementResult replaceBookedRoute(AssignedRoute route, int previousRouteVersionNo) {
        Objects.requireNonNull(route, ROUTE);
        RouteReplacementResult result =
                switch (status) {
                    case APPROVED -> replacementOf(route, previousRouteVersionNo);
                    case EXPIRED, REPLACED, VOIDED -> RouteReplacementResult.RETIRED;
                    case DRAFT, PENDING_APPROVAL, PRESENTED, ROUTING_REQUESTED, AWAITING_SHIPPER_APPROVAL ->
                        RouteReplacementResult.NOT_REPLACEABLE;
                };
        if (result == RouteReplacementResult.REPLACED) {
            assignedRoute = route;
            assignedRouteLegsReplaced = true;
        }
        return result;
    }

    private RouteReplacementResult replacementOf(AssignedRoute route, int previousRouteVersionNo) {
        if (assignedRoute.isSameVersionAs(route)) {
            return RouteReplacementResult.ALREADY_REPLACED;
        }
        return assignedRoute.isVersion(route.routingCaseNumber(), previousRouteVersionNo)
                ? RouteReplacementResult.REPLACED
                : RouteReplacementResult.PREVIOUS_VERSION_MISMATCH;
    }

    /**
     * 割り当てた経路版が再設計要になったことを写す（US-07 AC5、Q-INV-10、B-INV-05。Bolt 37e）。
     * 印は経路版の事実の写しで、見積りの状態は変えない。失効・置換済みの見積りにも付ける（判定には効かない。置換済み・失効の記録が先に
     * 返る。記録をそろえる）。すでに付いていれば最初の時刻を残す（冪等）。
     *
     * @param routingCaseNumber 案件番号
     * @param routeVersionNo 経路版番号
     * @param requiredAt 経路設計が再設計要にした時刻
     * @return 印を付けた結果
     */
    public RouteRedesignMarkResult markRouteRedesignRequired(
            String routingCaseNumber, int routeVersionNo, UtcInstant requiredAt) {
        Objects.requireNonNull(routingCaseNumber, "routingCaseNumber");
        Objects.requireNonNull(requiredAt, "requiredAt");
        if (assignedRoute == null) {
            return RouteRedesignMarkResult.NO_ROUTE;
        }
        if (!assignedRoute.isVersion(routingCaseNumber, routeVersionNo)) {
            return RouteRedesignMarkResult.ANOTHER_ROUTE_VERSION;
        }
        if (assignedRoute.redesignRequired()) {
            return RouteRedesignMarkResult.ALREADY_MARKED;
        }
        assignedRoute = assignedRoute.withRedesignRequiredAt(requiredAt);
        return RouteRedesignMarkResult.MARKED;
    }

    /**
     * 荷主が見積りと割り当てた経路を承認する（荷主承認待ち → 承認済み。US-24 AC4・AC5、Q-INV-07・10。Bolt 20）。
     *
     * @param approver 承認した荷主担当者
     * @param at 承認時刻（判定時刻）
     * @return 受け付けなかった理由（受け付けたら空）
     */
    public Optional<QuotationRejection> approveByShipper(UserId approver, UtcInstant at) {
        Objects.requireNonNull(approver, "approver");
        Optional<QuotationRejection> rejection = approvalRejectionAt(at);
        if (rejection.isPresent()) {
            return rejection;
        }
        shipperApproval = new ShipperApproval(approver, at);
        status = QuotationStatus.APPROVED;
        domainEvents.add(new QuotationApprovedByShipper(
                id.value(),
                quotationNo,
                transportRequestId.value(),
                transportRequestVersionNo,
                assignedRoute.routingCaseNumber(),
                assignedRoute.routeVersionNo(),
                approver.value(),
                at));
        return Optional.empty();
    }

    /**
     * 判定時刻に荷主が承認できないなら、その理由（Q-INV-07・10。Bolt 20）。置換済み・失効の記録を先に見て、承認済みなら
     * 期限を過ぎていても承認済みとして示し（二重送信の結果を誤らせない）、そうでなければ判定時刻で失効か、荷主承認待ちでないかを返す。
     * 荷主承認待ちなら最後に割り当てた経路の再設計要の印を見る（Q-INV-10。Bolt 37e。旧版の経路版は US-08）。画面の操作の出し分けもこれを使う。
     *
     * @return 承認できない理由（承認できるなら空）
     */
    public Optional<QuotationRejection> approvalRejectionAt(UtcInstant at) {
        Objects.requireNonNull(at, "at");
        Optional<QuotationRejection> retired = retiredRejection();
        if (retired.isPresent()) {
            return retired;
        }
        if (status == QuotationStatus.APPROVED) {
            return Optional.of(QuotationRejection.ALREADY_APPROVED);
        }
        if (isExpiredAt(at)) {
            return Optional.of(QuotationRejection.EXPIRED);
        }
        if (status != QuotationStatus.AWAITING_SHIPPER_APPROVAL) {
            return Optional.of(QuotationRejection.NOT_AWAITING_SHIPPER_APPROVAL);
        }
        return routeRejectionAt(at);
    }

    /** 割り当てた経路に再設計要の印があるか（画面の案内の出し分けに使う。US-07 AC5。Bolt 37e3）。 */
    public boolean isRouteRedesignRequired() {
        return assignedRoute != null && assignedRoute.redesignRequired();
    }

    /**
     * 割り当てた経路の最初の区間の出発予定が判定時刻と同時刻か前か（D-88。経路設計の確定の {@code ALREADY_DEPARTED} と同じ境界。
     * Bolt 37e4）。経路を割り当てていなければ false。
     */
    public boolean isRouteDepartedAt(UtcInstant at) {
        Objects.requireNonNull(at, "at");
        return assignedRoute != null
                && assignedRoute
                        .firstUnexecutedLeg()
                        .map(leg -> leg.isDepartedAt(at))
                        .orElse(true);
    }

    /** 割り当てた経路で荷主の承認と予約確定に使えない理由。再設計要の印を先に見て、次に出発済み（D-88。Bolt 37e4）。 */
    private Optional<QuotationRejection> routeRejectionAt(UtcInstant at) {
        Optional<QuotationRejection> redesign = routeRedesignRejection();
        if (redesign.isPresent()) {
            return redesign;
        }
        return isRouteDepartedAt(at) ? Optional.of(QuotationRejection.ROUTE_ALREADY_DEPARTED) : Optional.empty();
    }

    /** 割り当てた経路に再設計要の印があれば、その理由（Q-INV-10、B-INV-05。Bolt 37e）。 */
    private Optional<QuotationRejection> routeRedesignRejection() {
        return isRouteRedesignRequired() ? Optional.of(QuotationRejection.ROUTE_REDESIGN_REQUIRED) : Optional.empty();
    }

    /**
     * 判定時刻に失効しているか（Q-INV-06・07）。失効を記録した見積りと、承認待ち・提示済み・詳細設計依頼済みで判定時刻が有効期限と同時刻または後の
     * 見積りは失効。置換済みと作成中は失効でない。
     */
    public boolean isExpiredAt(UtcInstant judgedAt) {
        Objects.requireNonNull(judgedAt, "judgedAt");
        return status.isExpiredAt(expiry, judgedAt);
    }

    /**
     * 判定時刻に社内承認して提示できないなら、その理由（Q-INV-07。Bolt 11 レビュー R-07・R-16）。置換済み・失効の記録・
     * 判定時刻で失効（承認待ち・提示済みとも）を先に見て、そうでなければ承認待ちかを見る。画面の操作の出し分けもこれを使う。
     *
     * @return 提示できない理由（提示できるなら空）
     */
    public Optional<QuotationRejection> presentRejectionAt(UtcInstant at) {
        Objects.requireNonNull(at, "at");
        Optional<QuotationRejection> retired = retiredRejection();
        if (retired.isPresent()) {
            return retired;
        }
        if (isExpiredAt(at)) {
            return Optional.of(QuotationRejection.EXPIRED);
        }
        if (status != QuotationStatus.PENDING_APPROVAL) {
            return Optional.of(QuotationRejection.NOT_PENDING_APPROVAL);
        }
        return Optional.empty();
    }

    /**
     * 判定時刻に再見積りできないなら、その理由（Q-INV-07、D-85。Bolt 35b）。割り当てた経路に再設計要の印がある承認済み・荷主承認待ちを
     * 先に見て、期限内なら再設計要の理由で拒み、期限を過ぎていれば受け付ける（Bolt 37e3）。次に、承認済みなら判定時刻が
     * 有効期限より前（期限内）のときだけ拒み、期限を過ぎていれば受け付ける（旧版を失効にして経路を引き継ぐ）。その後に置換済み・失効の
     * 記録を見る。詳細設計依頼済みと
     * 荷主承認待ちは経路設計の途中なので再見積りできない（D-86）。ただし割り当てた経路に再設計要の印がある荷主承認待ちは、荷主が
     * 承認できず期限まで待つしかないので、承認済みと同じく期限を過ぎていれば受け付ける（新しい見積りは経路と印を引き継ぎ、承認は
     * 再設計（US-08）まで拒む。Bolt 37e の終了報告の承認の場で決めた出口）。承認待ち・提示済みは失効していても再見積りできる。
     * {@link #requoteInto(Quotation, UtcInstant)} と {@link #replaceWith(QuotationId, UtcInstant)} が使い、画面のボタン・GET と再見積りの
     * コマンドは社内の見積りの照会のサービスを通して使う（輸送要求の状態と版を先に見る。Bolt 11 レビュー R-07、D-85。Bolt 35c）。
     *
     * @param at 判定時刻
     * @return 再見積りできない理由（再見積りできるなら空）
     */
    public Optional<QuotationRejection> requoteRejectionAt(UtcInstant at) {
        Objects.requireNonNull(at, "at");
        // 印のある承認済み・荷主承認待ちは、期限内は再設計要の理由で拒み、期限の後は再見積りできる（D-86 の変更。Bolt 37e3 で期限内の
        // 理由を状態の理由から再設計要に改めた）
        if ((status == QuotationStatus.APPROVED || status == QuotationStatus.AWAITING_SHIPPER_APPROVAL)
                && routeRedesignRejection().isPresent()) {
            return isExpiredAt(at) ? Optional.empty() : Optional.of(QuotationRejection.ROUTE_REDESIGN_REQUIRED);
        }
        if (status == QuotationStatus.APPROVED) {
            return isExpiredAt(at) ? Optional.empty() : Optional.of(stillValidRejectionAt(at));
        }
        Optional<QuotationRejection> retired = retiredRejection();
        if (retired.isPresent()) {
            return retired;
        }
        if (status.isRoutingStarted()) {
            return Optional.of(QuotationRejection.ROUTING_REQUESTED);
        }
        return Optional.empty();
    }

    /**
     * 承認済みで期限内の見積りの再見積りを拒む理由。最初の区間が出発済みなら出発済み（本予約の確定へは進めない。受け付けるかどうかは
     * 変えない。D-88。Bolt 37e4）、そうでなければ本予約の確定へ進む。
     */
    private QuotationRejection stillValidRejectionAt(UtcInstant at) {
        return isRouteDepartedAt(at)
                ? QuotationRejection.ROUTE_ALREADY_DEPARTED
                : QuotationRejection.APPROVED_AND_STILL_VALID;
    }

    private Optional<QuotationRejection> retiredRejection() {
        return switch (status) {
            case EXPIRED -> Optional.of(QuotationRejection.EXPIRED);
            case REPLACED -> Optional.of(QuotationRejection.REPLACED);
            case VOIDED -> Optional.of(QuotationRejection.VOIDED);
            case DRAFT, PENDING_APPROVAL, PRESENTED, ROUTING_REQUESTED, AWAITING_SHIPPER_APPROVAL, APPROVED ->
                Optional.empty();
        };
    }

    /**
     * commit 時刻に予約確定に使えないなら、その理由（Q-INV-06、BR-10、ADR-016。Bolt 23）。置換済み・失効の記録を先に見て、
     * 次に commit 時刻での失効（有効期限と同時刻以後）、荷主の承認済みか、最後に割り当てた経路の再設計要の印を見る（B-INV-05。Bolt 37e）。
     * 予約は commit 時刻を渡して公開 API で問い合わせる。
     *
     * @param committedAt 予約確定の commit 時刻
     * @return 使えない理由（使えるなら空）
     */
    public Optional<QuotationRejection> bookingRejectionAt(UtcInstant committedAt) {
        Objects.requireNonNull(committedAt, "committedAt");
        Optional<QuotationRejection> retired = retiredRejection();
        if (retired.isPresent()) {
            return retired;
        }
        if (isExpiredAt(committedAt)) {
            return Optional.of(QuotationRejection.EXPIRED);
        }
        if (status != QuotationStatus.APPROVED) {
            return Optional.of(QuotationRejection.NOT_APPROVED);
        }
        return routeRejectionAt(committedAt);
    }

    /** 荷主に見えるか（提示した見積りだけ。承認待ちと、提示する前に置き換えた見積りは見えない。Q-INV-08。Bolt 12 レビュー R-19）。 */
    public boolean isVisibleToShipper() {
        return presentedAt != null;
    }

    /**
     * 荷主にもう一度の承認を求めた見積りか（荷主の承認の後に失効した見積りから経路と回答を引き継いだ再見積りを提示した。D-85。Bolt 35d）。
     * {@link #isReapprovalPresentation} で決める。どの見積りから引き継いだかの列は持たない（Bolt 35b の決定）。
     */
    public boolean isPresentedForReapproval() {
        return isReapprovalPresentation(respondedAt, presentedAt);
    }

    /**
     * 荷主の回答の時刻が提示の時刻より前なら、再承認の見積り（見積りの集約と読み取りモデル C-02 で共有する。D-85。Bolt 35d）。荷主の回答は
     * 提示の後にしかできない（{@link #responseRejectionAt}）ので、通常の流れでは回答の時刻は提示の時刻と同時刻か後になる。回答を引き継いだ
     * 再見積り（{@link #requoteInto}）だけが、提示の前の回答の時刻を持つ。この集約の中で守る順だけを使う（経路設計の時計に頼らない。Bolt 35d の
     * 開発レビューで経路の確定の時刻から改めた）。再設計（US-08）や荷主の辞退で回答の扱いが変わるときは見直す（D-88）。
     *
     * @param respondedAt 荷主の回答の時刻（回答していなければ null）
     * @param presentedAt 提示の時刻（提示していなければ null）
     */
    public static boolean isReapprovalPresentation(UtcInstant respondedAt, UtcInstant presentedAt) {
        return respondedAt != null
                && presentedAt != null
                && respondedAt.instant().isBefore(presentedAt.instant());
    }

    /** 作成中・承認待ち・提示済み・詳細設計依頼済みか（1 つの輸送要求に 1 つだけ。失効・置換済みは数えない。Q-INV-18）。 */
    public boolean isActive() {
        return status.countsAsActive();
    }

    public QuotationId id() {
        return id;
    }

    public TransportRequestId transportRequestId() {
        return transportRequestId;
    }

    public int quotationNo() {
        return quotationNo;
    }

    public int transportRequestVersionNo() {
        return transportRequestVersionNo;
    }

    public QuotationStatus status() {
        return status;
    }

    public Optional<PricingBasis> pricingBasis() {
        return Optional.ofNullable(pricingBasis);
    }

    public Optional<QuotationExpiry> expiry() {
        return Optional.ofNullable(expiry);
    }

    public Optional<RoutePolicy> routePolicy() {
        return Optional.ofNullable(routePolicy);
    }

    /** 社内承認者（提示済みのとき）。 */
    public Optional<UserId> approvedBy() {
        return Optional.ofNullable(approvedBy);
    }

    /** 提示時刻（提示済みのとき。社内承認の時刻と同じ）。 */
    public Optional<UtcInstant> presentedAt() {
        return Optional.ofNullable(presentedAt);
    }

    /** 置換先の見積り（置換済みのとき）。 */
    public Optional<QuotationId> replacedBy() {
        return Optional.ofNullable(replacedBy);
    }

    /** 回答者（荷主が回答したとき）。 */
    public Optional<UserId> respondedBy() {
        return Optional.ofNullable(respondedBy);
    }

    /** 荷主が辞退したか（失効として記録した辞退。US-24 AC2。W9 の Bolt 46）。 */
    public boolean isDeclined() {
        return declineReason != null;
    }

    /** 辞退の理由（荷主が辞退したとき）。 */
    public Optional<String> declineReason() {
        return Optional.ofNullable(declineReason);
    }

    /** 回答時刻（荷主が回答したとき）。 */
    public Optional<UtcInstant> respondedAt() {
        return Optional.ofNullable(respondedAt);
    }

    /** 割り当てた経路（荷主承認待ち・承認済みのとき）。 */
    public Optional<AssignedRoute> assignedRoute() {
        return Optional.ofNullable(assignedRoute);
    }

    /** 荷主承認（承認済みのとき）。 */
    public Optional<ShipperApproval> shipperApproval() {
        return Optional.ofNullable(shipperApproval);
    }

    /** 楽観ロックの版（読み込んだときの集約の版）。リポジトリが更新のときに照合する。 */
    public long aggregateVersion() {
        return aggregateVersion;
    }

    /**
     * 割り当てた経路版を差し替えて、区間を新しい経路版の区間に入れ替える必要があるか（再設計の確定。Bolt 84-1・84-2）。リポジトリが更新のときに
     * 見る。荷主承認待ちへ戻す差し替えも、承認を残す予約確定済みの差し替えも立つ（イベントの有無では決めない。週全体のレビューの指摘）。
     */
    public boolean assignedRouteLegsReplaced() {
        return assignedRouteLegsReplaced;
    }

    public List<Object> domainEvents() {
        return List.copyOf(domainEvents);
    }

    public void clearDomainEvents() {
        domainEvents.clear();
    }
}
