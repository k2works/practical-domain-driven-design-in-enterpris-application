package com.example.cargotracker.booking.interfaces.web;

import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentDecisionOutcome;
import com.example.cargotracker.booking.application.internal.queryservices.AmendmentDecisionPage;
import com.example.cargotracker.booking.application.internal.queryservices.BookingQueryService;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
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
 * S-24 から開く、変更・取消しの申請の判断の画面（US-05 AC5。Bolt 65）。画面そのものが確かめる領域になる（BR-13）。判断できるのは担当企業の
 * 営業担当者だけで（URL の認可は {@code /staff/**} の定め）、担当の外の予約は存在しない予約と同じ 404 にして試行を記録する。
 */
@Controller
@RequestMapping("/staff/bookings/{trackingNumber}/amendment-requests/{requestNo}/decision")
public class AmendmentDecisionController {

    private static final String VIEW = "booking/staff/bookings/decision";
    private static final String APPROVE = "APPROVE";
    private static final String REJECT = "REJECT";
    private static final String CARGO_MOVED_MESSAGE = "集荷の実績があるため、取消しを承認できません。申請は承認待ちのままです。有人の例外対応で扱ってください。";

    private final BookingQueryService queryService;
    private final AmendmentCommandService commandService;
    private final BookingOutOfScopeResponder outOfScope;

    public AmendmentDecisionController(
            BookingQueryService queryService,
            AmendmentCommandService commandService,
            BookingOutOfScopeResponder outOfScope) {
        this.queryService = queryService;
        this.commandService = commandService;
        this.outOfScope = outOfScope;
    }

    @GetMapping
    public String form(
            @PathVariable String trackingNumber,
            @PathVariable int requestNo,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        AmendmentDecisionPage.Found page = find(trackingNumber, requestNo, actor);
        if (page.request().status() != AmendmentStatus.PENDING) {
            return backWithProblem(
                    page.booking().trackingNumber().value(),
                    message(AmendmentDecisionRejection.ALREADY_DECIDED, requestNo),
                    redirectAttributes);
        }
        return show(page, new Input(page.booking().aggregateVersion(), "", "", false, false), null, model);
    }

    /** 判断を記録する（PRG）。入力の誤りは、選んだ判断と理由を残して描き直す。承認は確認のチェックを要る。 */
    @PostMapping
    public String decide(
            @PathVariable String trackingNumber,
            @PathVariable int requestNo,
            @RequestParam(defaultValue = "") String decision,
            @RequestParam(defaultValue = "") String note,
            @RequestParam(defaultValue = "") String confirm,
            @RequestParam(defaultValue = "") String priceAffected,
            @RequestParam(defaultValue = "") String routeAffected,
            @RequestParam long expectedVersion,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        Target target = new Target(trackingNumber, requestNo, actor);
        Input input =
                new Input(expectedVersion, decision, note, "yes".equals(priceAffected), "yes".equals(routeAffected));
        Optional<String> problem = inputProblem(target, decision, confirm);
        if (problem.isPresent()) {
            return redraw(target, input, problem.get(), model);
        }
        boolean approve = APPROVE.equals(decision);
        return switch (commandService.decide(new DecideAmendmentCommand(
                trackingNumber,
                requestNo,
                expectedVersion,
                approve,
                input.priceAffected(),
                input.routeAffected(),
                note,
                actor))) {
            case AmendmentDecisionOutcome.Decided(BookingStatus status) ->
                decided(target, approve, status, redirectAttributes);
            case AmendmentDecisionOutcome.Rejected(AmendmentDecisionRejection rejection) ->
                rejected(target, rejection, input, model, redirectAttributes);
            case AmendmentDecisionOutcome.HandedOver(String caseNumber) ->
                handedOver(target, caseNumber, redirectAttributes);
            case AmendmentDecisionOutcome.OutOfScope _ ->
                throw outOfScope.recordBookingAndNotFound(actor, trackingNumber);
            case AmendmentDecisionOutcome.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case AmendmentDecisionOutcome.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    /** 取消しの承認だけは、取り消せないことの確認を要る（CP-65-4）。 */
    private Optional<String> inputProblem(Target target, String decision, String confirm) {
        if (!APPROVE.equals(decision) && !REJECT.equals(decision)) {
            return Optional.of("承認か却下を選んでください");
        }
        boolean unconfirmed = APPROVE.equals(decision) && !"yes".equals(confirm);
        if (unconfirmed && isCancellation(find(target.trackingNumber(), target.requestNo(), target.actor()))) {
            return Optional.of("取り消せないことを確かめて、チェックを入れてください");
        }
        return Optional.empty();
    }

    private static boolean isCancellation(AmendmentDecisionPage.Found page) {
        return page.request().kind() == AmendmentKind.CANCELLATION;
    }

    private static String decided(
            Target target, boolean approve, BookingStatus status, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute(
                "result", "申請 " + target.requestNo() + (approve ? approved(status) : " を却下しました"));
        return redirectToDetail(target.trackingNumber());
    }

    /** 承認の時点で集荷の実績があったので、承認せず有人対応へ引き継いだ（US-05 AC6）。 */
    private static String handedOver(Target target, String caseNumber, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute(
                "result", "集荷の実績があるため承認せず、申請 " + target.requestNo() + " を有人対応へ引き継ぎました（受付番号 " + caseNumber + "）");
        return redirectToDetail(target.trackingNumber());
    }

    private static String approved(BookingStatus status) {
        return switch (status) {
            case CANCELLED -> " を承認し、予約を取り消しました";
            case AMENDING -> " を承認し、予約を変更中にしました";
            case CONFIRMED, IN_TRANSIT, COMPLETED -> " を承認しました（予約は確定済みのままです）";
        };
    }

    /** 理由の誤りは描き直し、判断できなくなっていた申請は詳細に戻して理由を示す。 */
    private String rejected(
            Target target,
            AmendmentDecisionRejection rejection,
            Input input,
            Model model,
            RedirectAttributes redirectAttributes) {
        String problem = rejection == AmendmentDecisionRejection.TRACKING_NOT_STARTED
                ? trackingNotStarted(find(target.trackingNumber(), target.requestNo(), target.actor()))
                : message(rejection, target.requestNo());
        return switch (rejection) {
            case STALE_VERSION -> stale(target, input, model, redirectAttributes);
            case NOTE_REQUIRED, NOTE_TOO_LONG -> redraw(target, input, problem, model);
            case ALREADY_DECIDED, NOT_CANCELLATION, NOT_CHANGE, NOT_BEFORE_PICKUP, CARGO_MOVED, TRACKING_NOT_STARTED ->
                backWithProblem(target.trackingNumber(), problem, redirectAttributes);
        };
    }

    /** 古い画面からの判断。入力を残して最新の版で描き直す。確認のチェックは外れる（US-05 AC7）。 */
    private String stale(Target target, Input input, Model model, RedirectAttributes redirectAttributes) {
        AmendmentDecisionPage.Found latest = find(target.trackingNumber(), target.requestNo(), target.actor());
        if (latest.request().status() != AmendmentStatus.PENDING) {
            return backWithProblem(
                    target.trackingNumber(),
                    message(AmendmentDecisionRejection.ALREADY_DECIDED, target.requestNo()),
                    redirectAttributes);
        }
        return show(latest, input.at(latest.booking().aggregateVersion()), BookingViews.STALE_NOTICE, model);
    }

    private String redraw(Target target, Input input, String problem, Model model) {
        return show(find(target.trackingNumber(), target.requestNo(), target.actor()), input, problem, model);
    }

    private AmendmentDecisionPage.Found find(String trackingNumber, int requestNo, AuthenticatedActor actor) {
        return switch (queryService.amendmentDecision(trackingNumber, requestNo, actor)) {
            case AmendmentDecisionPage.Found found -> found;
            case AmendmentDecisionPage.OutOfScope _ -> throw outOfScope.recordBookingAndNotFound(actor, trackingNumber);
            case AmendmentDecisionPage.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
    }

    private static String show(AmendmentDecisionPage.Found page, Input input, String problem, Model model) {
        model.addAttribute("trackingNumber", page.booking().trackingNumber().value());
        model.addAttribute("bookingStatus", BookingViews.status(page.booking().status()));
        model.addAttribute("request", BookingViews.staffAmendment(page.request()));
        model.addAttribute("cancellation", isCancellation(page));
        model.addAttribute("expectedVersion", input.expectedVersion());
        model.addAttribute("priceAffected", input.priceAffected());
        model.addAttribute("routeAffected", input.routeAffected());
        model.addAttribute("selectedDecision", input.decision());
        model.addAttribute("decisionNote", input.note());
        model.addAttribute("decisionProblem", problem);
        return VIEW;
    }

    /** 追跡の開始の前に承認できない理由は、申請の種類（変更・取消し）に合わせる（Bolt 69-1）。 */
    private static String trackingNotStarted(AmendmentDecisionPage.Found page) {
        String kind = isCancellation(page) ? "取消し" : "変更";
        return "追跡の開始を待っているため、" + kind + "を承認できません。追跡の開始が完了してから、もう一度判断してください。";
    }

    private static String message(AmendmentDecisionRejection rejection, int requestNo) {
        return switch (rejection) {
            case ALREADY_DECIDED -> "申請 " + requestNo + " は判断が済んでいます";
            case STALE_VERSION -> BookingViews.STALE_NOTICE;
            case NOT_CANCELLATION, NOT_CHANGE -> "申請の種類が違います";
            case NOT_BEFORE_PICKUP, CARGO_MOVED -> CARGO_MOVED_MESSAGE;
            case TRACKING_NOT_STARTED -> throw new IllegalArgumentException("申請の種類に合わせて文を作る: " + rejection);
            case NOTE_REQUIRED -> "判断の理由を入力してください";
            case NOTE_TOO_LONG -> "判断の理由は 4,000 文字以内で入力してください";
        };
    }

    private static String backWithProblem(
            String trackingNumber, String problem, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("problem", problem);
        return redirectToDetail(trackingNumber);
    }

    private static String redirectToDetail(String trackingNumber) {
        // 追跡番号は、照会かコマンドが予約を見つけた表記だけがここに来る
        return "redirect:/staff/bookings/" + trackingNumber;
    }

    /** 判断する対象と操作者。 */
    private record Target(String trackingNumber, int requestNo, AuthenticatedActor actor) {}

    /** 送られた期待版と判断と理由と影響（描き直しで残す）。期待版は、画面を開いたときの予約の版。 */
    private record Input(
            long expectedVersion, String decision, String note, boolean priceAffected, boolean routeAffected) {

        Input at(long version) {
            return new Input(version, decision, note, priceAffected, routeAffected);
        }
    }
}
