package com.example.cargotracker.tracking.interfaces.web;

import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionApprovalOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionDismissalOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingRecordCommandService;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordQueryService;
import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionApproval;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissalRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 主要実績の訂正の承認（US-13 AC1・AC5。Bolt 74）と却下（Bolt 74-1）。追跡管理者だけが使う（認可は {@code SecurityConfiguration} の
 * {@code /staff/tracking-records/**} とコマンドの役割の確かめ）。画面は BR-13 の確認の領域で、対象、現在状態、変更内容、影響、実行者を示す。
 * 登録者本人と反映できない訂正には、承認のボタンを出さずに理由を示す。担当範囲の外は試行を記録して 404。
 */
@Controller
@RequestMapping("/staff/tracking-records/{trackingNumber}/corrections/{correctionNo}")
public class CorrectionApprovalController {

    private static final String VIEW = "tracking/staff/corrections/approval";
    private static final String TO_DETAIL = "redirect:/staff/tracking-records/{trackingNumber}";
    private static final String PROBLEM = "problem";
    private static final String DISMISSAL_CONFLICT_MESSAGE = "ほかの更新が先にこの追跡記録を変更しました。最新の内容を確かめ、必要なら、もう一度却下してください。";
    private static final String CONFLICT_MESSAGE = "ほかの更新が先にこの追跡記録を変更しました。最新の内容を確かめ、必要なら、もう一度承認してください。";

    private final TrackingRecordQueryService queryService;
    private final TrackingRecordCommandService commandService;
    private final TrackingOutOfScopeResponder outOfScope;

    public CorrectionApprovalController(
            TrackingRecordQueryService queryService,
            TrackingRecordCommandService commandService,
            TrackingOutOfScopeResponder outOfScope) {
        this.queryService = queryService;
        this.commandService = commandService;
        this.outOfScope = outOfScope;
    }

    @GetMapping
    public String show(
            @PathVariable String trackingNumber,
            @PathVariable int correctionNo,
            AuthenticatedActor actor,
            Model model) {
        return render(trackingNumber, correctionNo, actor, model);
    }

    private String render(String trackingNumber, int correctionNo, AuthenticatedActor actor, Model model) {
        TrackingRecord trackingRecord = TrackingRecordViews.parseTrackingNumber(trackingNumber)
                .flatMap(number -> queryService.detail(number, actor))
                .orElseThrow(this::notFound);
        Correction correction = trackingRecord.corrections().stream()
                .filter(candidate -> candidate.correctionNo() == correctionNo)
                .findFirst()
                .orElseThrow(this::notFound);
        boolean own = correction.registeredBy().equals(actor.userId());
        CorrectionApproval preview = trackingRecord.previewCorrection(correctionNo);
        model.addAttribute("correction", TrackingRecordViews.approval(trackingRecord, correction, own));
        model.addAttribute("impact", CorrectionImpactViews.impact(trackingRecord, preview));
        model.addAttribute("executor", actor.displayName());
        model.addAttribute("selfRegistered", own && correction.isPending());
        model.addAttribute(
                "approvable", !own && correction.isPending() && preview instanceof CorrectionApproval.Approved);
        return VIEW;
    }

    /** 訂正を却下する（Bolt 74-1）。理由の誤りは同じ画面にエラー要約と入力を示し、ほかの拒否と競合は S-12 に戻して警告を示す。 */
    @PostMapping("/rejection")
    public String dismiss(
            @PathVariable String trackingNumber,
            @PathVariable int correctionNo,
            @RequestParam long expectedVersion,
            @RequestParam(defaultValue = "") String rejectionReason,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        TrackingNumber number = inScope(trackingNumber, actor);
        // 改行をそろえる（ブラウザは CR LF で送り、長さの上限の数え方がずれる）
        String reason = rejectionReason.replace("\r\n", "\n").strip();
        switch (commandService.dismissCorrection(number, correctionNo, expectedVersion, reason, actor)) {
            case CorrectionDismissalOutcome.Dismissed dismissed ->
                redirectAttributes.addFlashAttribute(
                        "result", "訂正 " + dismissed.correctionNo() + " を却下しました。同じ実績の次の訂正を登録できます。");
            case CorrectionDismissalOutcome.Refused(CorrectionDismissalRefusal refusal) -> {
                Optional<String> inputError = inputError(refusal);
                if (inputError.isPresent()) {
                    model.addAttribute("rejectionError", inputError.get());
                    model.addAttribute("rejectionReason", reason);
                    return render(trackingNumber, correctionNo, actor, model);
                }
                redirectAttributes.addFlashAttribute(PROBLEM, "訂正 " + correctionNo + " は却下できません。この訂正は承認待ちではありません。");
            }
            case CorrectionDismissalOutcome.Conflict _ ->
                redirectAttributes.addFlashAttribute(PROBLEM, DISMISSAL_CONFLICT_MESSAGE);
            case CorrectionDismissalOutcome.NotFound _ -> throw notFound();
            case CorrectionDismissalOutcome.OutOfScope _ -> throw outOfScope.recordAndNotFound(actor, number.value());
            case CorrectionDismissalOutcome.NotPermitted _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return TO_DETAIL;
    }

    /** 入力を直せば受け付ける理由の文（ほかの理由は空）。 */
    private static Optional<String> inputError(CorrectionDismissalRefusal refusal) {
        return switch (refusal) {
            case REASON_REQUIRED -> Optional.of(MilestoneFormConverter.REQUIRED_MESSAGE);
            case REASON_TOO_LONG -> Optional.of("4000 文字までで入力してください");
            case NOT_FOUND, NOT_PENDING -> Optional.empty();
        };
    }

    /** 状態を変える POST の前の確かめ。範囲の外なら試行を記録して 404。 */
    private TrackingNumber inScope(String trackingNumber, AuthenticatedActor actor) {
        TrackingNumber number =
                TrackingRecordViews.parseTrackingNumber(trackingNumber).orElseThrow(this::notFound);
        if (queryService.outOfScope(number, actor)) {
            throw outOfScope.recordAndNotFound(actor, number.value());
        }
        return number;
    }

    @PostMapping("/approval")
    public String approve(
            @PathVariable String trackingNumber,
            @PathVariable int correctionNo,
            @RequestParam long expectedVersion,
            AuthenticatedActor actor,
            RedirectAttributes redirectAttributes) {
        TrackingNumber number = inScope(trackingNumber, actor);
        switch (commandService.approveCorrection(number, correctionNo, expectedVersion, actor)) {
            case CorrectionApprovalOutcome.Approved approved ->
                redirectAttributes.addFlashAttribute(
                        "result",
                        "訂正 " + approved.correctionNo() + " を承認しました。現在状態は「"
                                + TrackingRecordViews.status(approved.currentStatus()) + "」です。");
            case CorrectionApprovalOutcome.Rejected(var reason) ->
                redirectAttributes.addFlashAttribute(
                        PROBLEM, "訂正 " + correctionNo + " は承認できません。" + CorrectionImpactViews.rejection(reason));
            case CorrectionApprovalOutcome.Conflict _ ->
                redirectAttributes.addFlashAttribute(PROBLEM, CONFLICT_MESSAGE);
            case CorrectionApprovalOutcome.NotFound _ -> throw notFound();
            case CorrectionApprovalOutcome.OutOfScope _ -> throw outOfScope.recordAndNotFound(actor, number.value());
            case CorrectionApprovalOutcome.NotPermitted _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return TO_DETAIL;
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
