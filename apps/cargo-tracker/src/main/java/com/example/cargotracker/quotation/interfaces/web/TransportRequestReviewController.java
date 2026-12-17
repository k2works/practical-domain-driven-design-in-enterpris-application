package com.example.cargotracker.quotation.interfaces.web;

import com.example.cargotracker.platform.web.DurationDisplay;
import com.example.cargotracker.quotation.application.internal.commands.ApproveTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.SendBackTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commandservices.ReviewOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.TransportRequestReviewService;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffQuotationQueryService;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestLookup;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestQueryService;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.entities.ReviewRecord;
import com.example.cargotracker.quotation.domain.model.valueobjects.AwaitingBookingSummary;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.ReviewDecision;
import com.example.cargotracker.quotation.domain.model.valueobjects.ReviewRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestSummary;
import com.example.cargotracker.quotation.domain.model.valueobjects.Withdrawal;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.ScopedResourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 社内業務 Web の見積依頼の審査（S-02 受付一覧、S-03 審査。US-02、Bolt 5）。
 * 営業担当者が扱えるのは担当企業の見積依頼だけ（Bolt 38f。US-16 AC4）。担当範囲の外は見つからない扱い（404）にし、確定の試行
 * （POST）だけをアクセス・監査の記録に残す（SEC-12。{@link StaffOutOfScopeResponder}）。判断者はログインした営業担当者（認証の主体。
 * ADR-012）。
 */
@Controller
@RequestMapping("/staff/transport-requests")
public class TransportRequestReviewController {

    private static final String LIST_VIEW = "quotation/staff/transport-requests/list";
    private static final String STAFF_TRANSPORT_REQUESTS = "/staff/transport-requests/";
    private static final String QUOTATIONS = "/quotations/";
    private static final String REVIEW_VIEW = "quotation/staff/transport-requests/review";

    /** 審査の入力の項目のキーから、エラー要約に出す表示名への対応。 */
    private static final Map<String, String> FIELD_LABELS =
            Map.of("rationale", "根拠", "reason", "理由", "missingItems", "不足事項");

    private final TransportRequestReviewService reviewService;
    private final StaffTransportRequestQueryService queryService;
    private final StaffQuotationQueryService quotationQueryService;
    private final ProvisionalConsigneeProperties provisionalConsignees;
    private final StaffOutOfScopeResponder outOfScope;
    private final Clock clock;

    public TransportRequestReviewController(
            TransportRequestReviewService reviewService,
            StaffTransportRequestQueryService queryService,
            StaffQuotationQueryService quotationQueryService,
            ProvisionalConsigneeProperties provisionalConsignees,
            StaffOutOfScopeResponder outOfScope,
            Clock clock) {
        this.reviewService = reviewService;
        this.queryService = queryService;
        this.quotationQueryService = quotationQueryService;
        this.provisionalConsignees = provisionalConsignees;
        this.outOfScope = outOfScope;
        this.clock = clock;
    }

    /**
     * S-02 受付一覧。審査中と見積り作成中の見積依頼を、それぞれ最初の提出時刻の古い順（待たせている順）に示す（見積り作成中は Bolt 10）。
     * 見積提示済みの見積依頼は、最新の見積りを有効期限の近い順に示し、見積り（S-04）を開ける（Bolt 11 レビュー R-02、D-38）。
     * どの表も担当企業の見積依頼だけで、担当企業がまだなければ、そのことと頼む先を示す（Bolt 38f）。
     */
    @GetMapping
    public String list(AuthenticatedActor actor, Model model) {
        model.addAttribute("noAssignedCompanies", actor.hasNoAssignedCompanies());
        model.addAttribute(
                "requests",
                queryService.findUnderReview(actor).stream().map(this::row).toList());
        model.addAttribute(
                "quotingRequests",
                queryService.findQuoting(actor).stream().map(this::row).toList());
        UtcInstant now = new UtcInstant(clock.instant());
        model.addAttribute(
                "quotedRequests",
                quotationQueryService.findQuotedSummaries(actor).stream()
                        .map(summary -> new QuotedRow(
                                QuotationViews.label(summary.number(), summary.quotationNo()),
                                STAFF_TRANSPORT_REQUESTS + summary.number().text() + QUOTATIONS + summary.quotationNo(),
                                QuotationViews.effectiveStatus(summary.status(), summary.expiresAt(), now),
                                TransportRequestLabels.staffDateTime(summary.expiresAt())))
                        .toList());
        // 経路設計中（Bolt 12、US-24 AC1）。荷主が詳細経路設計を依頼した見積りを依頼時刻の古い順に示し、見積り（S-04）を開ける。
        // Bolt 20 から荷主承認待ちも並べ、経路の確定の時刻を示す（Bolt 23b。D-78）。荷主が承認した見積りは予約の確定待ちの表へ
        model.addAttribute(
                "routingRequests",
                quotationQueryService.findRoutingRequestedSummaries(actor).stream()
                        .map(summary -> new RoutingRow(
                                QuotationViews.label(summary.number(), summary.quotationNo()),
                                STAFF_TRANSPORT_REQUESTS + summary.number().text() + QUOTATIONS + summary.quotationNo(),
                                QuotationViews.effectiveStatus(summary.status(), summary.expiresAt(), now),
                                TransportRequestLabels.staffDateTime(summary.requestedAt()),
                                summary.routeConfirmedAt() == null
                                        ? null
                                        : TransportRequestLabels.staffDateTime(summary.routeConfirmedAt()),
                                TransportRequestLabels.staffDateTime(summary.expiresAt())))
                        .toList());
        // 予約の確定待ち（US-04、D-78。Bolt 23b）。荷主が承認した見積りを有効期限の近い順に示す。有効期限の前は本予約の確定（S-09。
        // 予約の画面。URL だけでつなぎ、予約のコードには依存しない）を、失効した見積りは再見積り（S-04）を、再見積りした後で提示する前の
        // 見積り（経路を引き継いだ承認待ち）は見積り（S-04）を開ける（D-85。Bolt 35c）
        List<AwaitingBookingRow> awaitingBookings = quotationQueryService.findAwaitingBookingSummaries(actor).stream()
                .map(summary -> awaitingBookingRow(summary, now))
                .toList();
        model.addAttribute("awaitingBookings", awaitingBookings);
        model.addAttribute(
                "anyAwaitingInternal", awaitingBookings.stream().anyMatch(row -> row.shipperApprovedAt() == null));
        return LIST_VIEW;
    }

    /** S-03 審査。 */
    @GetMapping("/{number}")
    public String review(@PathVariable String number, AuthenticatedActor actor, Model model) {
        TransportRequest request = find(number, actor);
        ReviewForm form = new ReviewForm();
        form.setVersionNo(request.currentVersion().versionNo());
        model.addAttribute("reviewForm", form);
        return showReview(request, model);
    }

    /**
     * 審査を確定する・差し戻す。確定したら見積りの作成（S-04）へ、差し戻したら受付一覧へ移り、結果を示す（PRG。Bolt 10）。
     * 受け付けなかったら、理由を示して審査画面を出し直す。判断と版番号が送られていなければ、要求そのものの誤り（400）とする。
     * 担当範囲は入力の解釈より先に判定し、範囲の外なら入力によらず試行を記録して 404 にする（Bolt 38f）。
     */
    @PostMapping("/{number}/reviews")
    public String submitReview(
            @PathVariable String number,
            AuthenticatedActor actor,
            @ModelAttribute ReviewForm reviewForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        TransportRequestNumber transportRequestNumber = TransportRequestViews.parseNumber(number)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        rejectOutOfScope(transportRequestNumber, actor);
        ReviewDecision decision = decision(reviewForm.getDecision());
        if (reviewForm.getVersionNo() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "審査の対象の版番号がありません");
        }
        int versionNo = reviewForm.getVersionNo();
        UserId reviewer = actor.userId();
        ReviewOutcome outcome =
                switch (decision) {
                    case APPROVED ->
                        reviewService.approve(
                                new ApproveTransportRequestCommand(
                                        transportRequestNumber, versionNo, reviewer, reviewForm.getRationale()),
                                actor);
                    case SENT_BACK ->
                        reviewService.sendBack(
                                new SendBackTransportRequestCommand(
                                        transportRequestNumber,
                                        versionNo,
                                        reviewer,
                                        reviewForm.getReason(),
                                        reviewForm.getMissingItems()),
                                actor);
                };
        return switch (outcome) {
            case ReviewOutcome.Reviewed reviewed -> {
                redirectAttributes.addFlashAttribute("result", resultMessage(reviewed));
                yield reviewed.decision() == ReviewDecision.APPROVED
                        ? "redirect:/staff/transport-requests/"
                                + reviewed.number().text() + "/quotations/new"
                        : "redirect:/staff/transport-requests";
            }
            case ReviewOutcome.Rejected(ReviewRejection reason, int currentVersionNo) -> {
                reject(reason, currentVersionNo, decision, reviewForm, bindingResult);
                yield showReview(find(number, actor), model);
            }
            case ReviewOutcome.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case ReviewOutcome.OutOfScope _ ->
                throw outOfScope.recordAndNotFound(actor, ScopedResourceKind.TRANSPORT_REQUEST, number);
            case ReviewOutcome.Conflict _ -> {
                bindingResult.reject("conflict", "他の利用者が先に更新しました。受付一覧から開き直してください");
                yield showReview(find(number, actor), model);
            }
        };
    }

    /** 担当範囲の外への確定の試行を記録して 404 にする。見つからなければここでは何もせず、コマンドが見つからない結果を返す。 */
    private void rejectOutOfScope(TransportRequestNumber number, AuthenticatedActor actor) {
        if (queryService.findByNumber(number, actor) instanceof StaffTransportRequestLookup.OutOfScope) {
            throw outOfScope.recordAndNotFound(actor, ScopedResourceKind.TRANSPORT_REQUEST, number.text());
        }
    }

    /** 判断の値を解釈する。知らない値やないときは、取り違えを防ぐため要求そのものの誤り（400）とする（Bolt 5 レビュー R-01）。 */
    private static ReviewDecision decision(String value) {
        if (value == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "審査の判断がありません");
        }
        try {
            return ReviewDecision.valueOf(value);
        } catch (IllegalArgumentException _) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "審査の判断の値が正しくありません");
        }
    }

    private static void reject(
            ReviewRejection reason,
            int currentVersionNo,
            ReviewDecision decision,
            ReviewForm form,
            BindingResult errors) {
        String field = decision == ReviewDecision.APPROVED ? "rationale" : "reason";
        RejectionMessage message =
                switch (reason) {
                    case RATIONALE_REQUIRED ->
                        RejectionMessage.forField(
                                field, decision == ReviewDecision.APPROVED ? "審査を確定する根拠を入力してください" : "差し戻す理由を入力してください");
                    case RATIONALE_TOO_LONG -> RejectionMessage.forField(field, "4,000 文字までで入力してください");
                    case MISSING_ITEMS_TOO_LONG -> RejectionMessage.forField("missingItems", "4,000 文字までで入力してください");
                    case STALE_VERSION ->
                        RejectionMessage.global("この見積依頼は新しい版 " + currentVersionNo + " が出されています。版 " + currentVersionNo
                                + " の内容を確かめてから、根拠・理由を書き直してください");
                    case NOT_UNDER_REVIEW -> RejectionMessage.global("この見積依頼は審査中ではありません。受付一覧から確かめてください");
                };
        if (message.field() == null) {
            errors.reject(reason.name(), message.text());
        } else {
            errors.rejectValue(message.field(), reason.name(), message.text());
        }
        if (reason == ReviewRejection.STALE_VERSION) {
            // 古い版に向けて書いた根拠・理由のまま、新しい版を確かめずに確定させない（Bolt 5 レビュー R-11）
            form.setVersionNo(currentVersionNo);
            form.setRationale(null);
            form.setReason(null);
        }
    }

    private String showReview(TransportRequest request, Model model) {
        Map<String, String> rows = TransportRequestViews.termsRows(
                request.currentVersion(), provisionalConsignees, TransportRequestLabels::staffDateTime);
        model.addAttribute(
                "numberWithVersion",
                TransportRequestLabels.numberWithVersion(
                        request.number(), request.currentVersion().versionNo()));
        model.addAttribute("number", request.number().text());
        model.addAttribute("statusLabel", TransportRequestLabels.status(request));
        model.addAttribute(
                "withdrawalReason", request.withdrawal().map(Withdrawal::reason).orElse(null));
        model.addAttribute("terms", rows);
        model.addAttribute(
                "history",
                request.reviewRecords().stream()
                        .map(TransportRequestReviewController::history)
                        .toList());
        model.addAttribute("fieldLabels", FIELD_LABELS);
        model.addAttribute(
                "documents",
                RequiredDocumentViews.rows(request, "/staff/transport-requests", queryService.scanStatuses(request)));
        return REVIEW_VIEW;
    }

    /** 必要書類を取得する（D-20: 営業担当者は開ける）。ブラウザの中で開かせず、ダウンロードさせる。 */
    @GetMapping("/{number}/versions/{versionNo}/documents/{documentNo}")
    public ResponseEntity<byte[]> document(
            @PathVariable String number,
            @PathVariable int versionNo,
            @PathVariable int documentNo,
            AuthenticatedActor actor) {
        return TransportRequestViews.parseNumber(number)
                .flatMap(found -> queryService.findDocument(found, versionNo, documentNo, actor))
                .map(RequiredDocumentViews::respond)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private Row row(TransportRequestSummary summary) {
        return new Row(
                summary.number().text(),
                summary.versionNo(),
                TransportRequestLabels.staffDateTime(summary.firstSubmittedAt()),
                DurationDisplay.waiting(
                        Duration.between(summary.firstSubmittedAt().instant(), clock.instant())),
                summary.origin().unLocode() + " → " + summary.destination().unLocode(),
                TransportRequestLabels.staffDateTime(summary.arrivalDeadline()),
                TransportRequestLabels.cargoCategory(summary.cargoCategory()));
    }

    private static History history(ReviewRecord reviewRecord) {
        return new History(
                "版 " + reviewRecord.versionNo(),
                TransportRequestLabels.decision(reviewRecord.decision()),
                reviewRecord.rationale(),
                TransportRequestLabels.missingItems(reviewRecord.missingItems()),
                TransportRequestLabels.staffDateTime(reviewRecord.decidedAt()));
    }

    /** 担当範囲の中の輸送要求を引き当てる。見つからなくても範囲の外でも 404（照会は記録しない。Bolt 38f）。 */
    private TransportRequest find(String number, AuthenticatedActor actor) {
        return TransportRequestViews.parseNumber(number)
                .flatMap(parsed -> queryService.findByNumber(parsed, actor).inScope())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static String resultMessage(ReviewOutcome.Reviewed reviewed) {
        String target = TransportRequestLabels.numberWithVersion(reviewed.number(), reviewed.versionNo());
        return reviewed.decision() == ReviewDecision.APPROVED ? target + " の審査を確定しました" : target + " を差し戻しました";
    }

    /**
     * 拒否の理由を示す場所と文言。
     *
     * @param field 誤りを付ける入力の項目（入力の誤りでない拒否は null）
     * @param text 文言
     */
    private record RejectionMessage(String field, String text) {

        static RejectionMessage forField(String field, String text) {
            return new RejectionMessage(field, text);
        }

        static RejectionMessage global(String text) {
            return new RejectionMessage(null, text);
        }
    }

    /**
     * 受付一覧の 1 行。
     *
     * @param number 業務番号
     * @param versionNo 版番号
     * @param firstSubmittedAt 最初の提出時刻（社内の日時表示）
     * @param waiting 最初の提出から待っている時間
     * @param route 出発地 → 目的地
     * @param arrivalDeadline 希望到着期限（社内の日時表示）
     * @param cargoCategory 貨物種別
     */
    public record Row(
            String number,
            int versionNo,
            String firstSubmittedAt,
            String waiting,
            String route,
            String arrivalDeadline,
            String cargoCategory) {}

    /**
     * 受付一覧の見積提示済みの 1 行。
     *
     * @param label 最新の見積りの表記（例: TR-2026-0001 見積 2）
     * @param path 最新の見積り（S-04）のパス
     * @param status 状態（表示する時刻で失効していれば「失効」）
     * @param expiresAt 有効期限（社内の日時）
     */
    public record QuotedRow(String label, String path, String status, String expiresAt) {}

    /**
     * 受付一覧の経路設計中の 1 行（Bolt 12）。
     *
     * @param label 詳細設計依頼済みの見積りの表記（例: TR-2026-0001 見積 1）
     * @param path 見積り（S-04）のパス
     * @param status 状態（表示する時刻で失効していれば「失効」。Bolt 12 レビュー R-02）
     * @param requestedAt 依頼時刻（社内の日時）
     * @param expiresAt 有効期限（社内の日時）
     */
    public record RoutingRow(
            String label, String path, String status, String requestedAt, String routeConfirmedAt, String expiresAt) {}

    /** 予約の確定待ちの行の経路の注（再設計要を先に見る。どちらでもなければ空）。 */
    private static String routeNote(AwaitingBookingSummary summary, UtcInstant now) {
        if (summary.routeRedesignRequired()) {
            return "（経路が再設計要）";
        }
        return summary.isRouteDepartedAt(now) ? "（最初の区間が出発済み）" : "";
    }

    /**
     * 受付一覧の予約の確定待ちの 1 行（Bolt 23b）。
     *
     * @param label 見積りの表記（例: TR-2026-0001 見積 1）
     * @param route 割り当てた経路（案件番号と経路版）
     * @param status 状態（表示する時刻で失効していれば「失効（荷主承認済み）」。経路を引き継いだ再見積りは「承認待ち」）
     * @param shipperApprovedAt 荷主の承認時刻（社内の日時。経路を引き継いだ承認待ちは null で「—」と示す）
     * @param expiresAt 有効期限（社内の日時）
     * @param expired 失効しているか（本予約の確定の入口を出さず、再見積り（S-04）を開く。D-85。Bolt 35c）
     * @param actionPath 本予約の確定（S-09）、再見積り（S-04）、または見積り（S-04）のパス
     * @param actionLabel 操作のリンクの名前
     */
    public record AwaitingBookingRow(
            String label,
            String route,
            String status,
            String shipperApprovedAt,
            String expiresAt,
            boolean expired,
            String actionPath,
            String actionLabel) {}

    private static AwaitingBookingRow awaitingBookingRow(AwaitingBookingSummary summary, UtcInstant now) {
        String label = QuotationViews.label(summary.number(), summary.quotationNo());
        String quotationPath = STAFF_TRANSPORT_REQUESTS + summary.number().text() + QUOTATIONS + summary.quotationNo();
        String note = routeNote(summary, now);
        String route = summary.routingCaseNumber() + " 版 " + summary.routeVersionNo() + note;
        String expiresAt = TransportRequestLabels.staffDateTime(summary.expiresAt());
        if (summary.status() == QuotationStatus.PENDING_APPROVAL) {
            // 経路を引き継いだ承認待ち（再見積りの後で提示の前。D-85。Bolt 35c）。提示の前に失効していれば、また再見積りする
            boolean expired = QuotationViews.isExpired(summary.status(), summary.expiresAt(), now);
            return new AwaitingBookingRow(
                    label,
                    route,
                    QuotationViews.effectiveStatus(summary.status(), summary.expiresAt(), now),
                    null,
                    expiresAt,
                    expired,
                    expired ? quotationPath + "/requotation" : quotationPath,
                    label + (expired ? " を再見積りする" : " を開く（承認待ち）"));
        }
        boolean expired = QuotationViews.isExpired(QuotationStatus.APPROVED, summary.expiresAt(), now);
        if (!note.isEmpty() && !expired) {
            // 割り当てた経路が再設計要（US-07 AC5。Bolt 37e3）か最初の区間が出発済み（D-88。Bolt 37e4）の承認済みは本予約の入口を出さず、
            // 見積り（S-04）を開ける
            return new AwaitingBookingRow(
                    label,
                    route,
                    QuotationViews.effectiveStatus(QuotationStatus.APPROVED, summary.expiresAt(), now),
                    TransportRequestLabels.staffDateTime(summary.shipperApprovedAt()),
                    expiresAt,
                    false,
                    quotationPath,
                    label + " を開く" + note);
        }
        return new AwaitingBookingRow(
                label,
                route,
                QuotationViews.effectiveStatus(QuotationStatus.APPROVED, summary.expiresAt(), now),
                TransportRequestLabels.staffDateTime(summary.shipperApprovedAt()),
                expiresAt,
                expired,
                expired
                        ? quotationPath + "/requotation"
                        : "/staff/bookings/new?transportRequest="
                                + summary.number().text() + "&quotation=" + summary.quotationNo(),
                label + (expired ? " を再見積りする" : " の本予約の確定へ"));
    }

    /**
     * 審査画面の審査記録の 1 行（これまでの判断）。
     *
     * @param version 対象の版
     * @param decision 判断
     * @param rationale 根拠（確定）または理由（差戻し）
     * @param missingItems 不足事項
     * @param decidedAt 判断時刻（社内の日時表示）
     */
    public record History(String version, String decision, String rationale, String missingItems, String decidedAt) {}
}
