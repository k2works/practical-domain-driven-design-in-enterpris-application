package com.example.cargotracker.booking.interfaces.web;

import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequestOutcome;
import com.example.cargotracker.booking.application.internal.queryservices.AmendmentApprovalLinkQueryService;
import com.example.cargotracker.booking.application.internal.queryservices.CustomerBookingPage;
import com.example.cargotracker.booking.application.internal.queryservices.CustomerBookingQueryService;
import com.example.cargotracker.booking.application.internal.queryservices.RecentBookings;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.Arrays;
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
 * C-06 予約一覧（荷主担当者。Bolt 27b）。ログインした荷主担当者の企業の本予約だけを一覧する。企業での絞り込みは照会のサービス
 * （リポジトリの照会）が担い、この画面は企業を比べない（BR-07。C-10 と同じ形）。行から C-10 の照会の結果と C-04 へは URL で
 * つなぎ、追跡・見積りの型を参照しない（BC の独立）。
 */
@Controller
@RequestMapping(CustomerBookingController.BASE_PATH)
public class CustomerBookingController {

    static final String BASE_PATH = "/customer/bookings";
    private static final String LIST_VIEW = "booking/bookings/list";

    private static final String DETAIL_VIEW = "booking/bookings/show";
    private static final String AMENDMENT_VIEW = "booking/bookings/amendment-new";
    private static final String AMENDMENT_PATH = "/{trackingNumber}/amendment-requests/new";
    private static final String RESULT = "result";
    private static final String PROBLEM = "problem";

    private final CustomerBookingQueryService queryService;
    private final AmendmentCommandService commandService;
    private final BookingOutOfScopeResponder outOfScope;
    private final AmendmentApprovalLinkQueryService approvalLinks;

    public CustomerBookingController(
            CustomerBookingQueryService queryService,
            AmendmentCommandService commandService,
            BookingOutOfScopeResponder outOfScope,
            AmendmentApprovalLinkQueryService approvalLinks) {
        this.queryService = queryService;
        this.commandService = commandService;
        this.outOfScope = outOfScope;
        this.approvalLinks = approvalLinks;
    }

    /** 自社の本予約の一覧。確定時刻の新しい順に上限まで示し、上限を超えたかを示す。 */
    @GetMapping
    public String list(AuthenticatedActor actor, Model model) {
        RecentBookings recent = queryService.recent(actor.companyId());
        model.addAttribute("bookings", BookingViews.customerList(recent));
        model.addAttribute("truncated", recent.truncated());
        model.addAttribute("limit", recent.limit());
        return LIST_VIEW;
    }

    /** C-07 予約の詳細（US-05 AC3。Bolt 64）。 */
    @GetMapping("/{trackingNumber}")
    public String detail(@PathVariable String trackingNumber, AuthenticatedActor actor, Model model) {
        CustomerBookingPage.Found found = find(trackingNumber, actor);
        model.addAttribute(
                "booking",
                BookingViews.customerDetail(found.booking(), found.sagaStatus(), approvalLinks.find(found.booking())));
        return DETAIL_VIEW;
    }

    /** 変更・取消しの申請の画面。申請できなければ詳細に戻して理由を示す。 */
    @GetMapping(AMENDMENT_PATH)
    public String amendment(
            @PathVariable String trackingNumber,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        Booking booking = find(trackingNumber, actor).booking();
        // 集荷の後の予約も同じ画面で受け、有人対応へ引き継ぐ（US-05 AC6）
        Optional<AmendmentRejection> refused = booking.checkRequestable();
        if (refused.isPresent()) {
            return backToDetail(booking.trackingNumber().value(), refused.get(), redirectAttributes);
        }
        return showAmendment(booking, new Form(booking.aggregateVersion(), "", ""), null, model);
    }

    /** 変更・取消しを申請する（PRG）。入力の誤りは、選んだ種類と入力を残して描き直す。 */
    @PostMapping(AMENDMENT_PATH)
    public String requestAmendment(
            @PathVariable String trackingNumber,
            @RequestParam(defaultValue = "") String kind,
            @RequestParam(defaultValue = "") String detail,
            @RequestParam long expectedVersion,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        Optional<AmendmentKind> selected = Arrays.stream(AmendmentKind.values())
                .filter(value -> value.name().equals(kind))
                .findFirst();
        if (selected.isEmpty()) {
            return showAmendment(
                    find(trackingNumber, actor).booking(),
                    new Form(expectedVersion, "", detail),
                    "申請の種類を選んでください",
                    model);
        }
        return switch (commandService.request(
                new RequestAmendmentCommand(trackingNumber, expectedVersion, selected.get(), detail, actor))) {
            case AmendmentRequestOutcome.Requested(int requestNo) -> {
                redirectAttributes.addFlashAttribute(
                        RESULT, "変更・取消しの申請を受け付けました（申請 " + requestNo + "）。営業担当者の承認をお待ちください。");
                yield redirectToDetail(trackingNumber);
            }
            case AmendmentRequestOutcome.HandedOver(int requestNo, String caseNumber) -> {
                redirectAttributes.addFlashAttribute(
                        RESULT,
                        "集荷の後のため、通常の手続きでは受け付けられません。内容と理由を記録し、担当者の対応に引き継ぎました（申請 " + requestNo + "、受付番号 " + caseNumber
                                + "）。");
                yield redirectToDetail(trackingNumber);
            }
            case AmendmentRequestOutcome.Rejected(AmendmentRejection rejection) ->
                refused(
                        rejection,
                        new Target(trackingNumber, actor),
                        new Form(expectedVersion, kind, detail),
                        new View(model, redirectAttributes));
            case AmendmentRequestOutcome.OutOfScope _ ->
                throw outOfScope.recordBookingAndNotFound(actor, trackingNumber);
            case AmendmentRequestOutcome.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case AmendmentRequestOutcome.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    /** 受け付けなかった申請。入力の誤りは描き直し、いまの状態で申請できないものは詳細に戻して理由を示す。 */
    private String refused(AmendmentRejection rejection, Target target, Form form, View view) {
        return switch (rejection) {
            case DETAIL_REQUIRED, DETAIL_TOO_LONG ->
                showAmendment(latest(target), form, BookingViews.amendmentNotice(rejection), view.model());
            case STALE_VERSION -> stale(latest(target), form, view);
            case ALREADY_PENDING, NOT_BEFORE_PICKUP, CANCELLED, UNDER_AMENDMENT ->
                backToDetail(target.trackingNumber(), rejection, view.redirectAttributes());
        };
    }

    /** 描き直すときにだけ、最新の予約を引く。 */
    private Booking latest(Target target) {
        return find(target.trackingNumber(), target.actor()).booking();
    }

    /** 申請の対象と操作者。 */
    private record Target(String trackingNumber, AuthenticatedActor actor) {}

    /** 描き直しと、詳細へ戻るときの結果の受け渡し先。 */
    private record View(Model model, RedirectAttributes redirectAttributes) {}

    /** 自社の予約を引く。ない予約と他社の予約は同じ 404 にし、他社の試行は記録する（BR-07）。 */
    private CustomerBookingPage.Found find(String trackingNumber, AuthenticatedActor actor) {
        return switch (queryService.detail(trackingNumber, actor.companyId())) {
            case CustomerBookingPage.Found found -> found;
            case CustomerBookingPage.OutOfScope _ -> throw outOfScope.recordBookingAndNotFound(actor, trackingNumber);
            case CustomerBookingPage.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
    }

    /**
     * 古い画面からの申請。入力を残して最新の版で描き直し、更新されたことを示す。最新の状態では申請できなければ、詳細に戻して理由も続けて示す
     * （US-05 AC7）。
     */
    private static String stale(Booking latest, Form form, View view) {
        Optional<AmendmentRejection> refused = latest.checkRequestable();
        if (refused.isPresent()) {
            view.redirectAttributes()
                    .addFlashAttribute(
                            PROBLEM, BookingViews.STALE_NOTICE + BookingViews.amendmentNotice(refused.get()));
            return redirectToDetail(latest.trackingNumber().value());
        }
        return showAmendment(
                latest,
                new Form(latest.aggregateVersion(), form.kind(), form.detail()),
                BookingViews.STALE_NOTICE,
                view.model());
    }

    /** 申請の画面の入力。期待版は、画面を開いたときの予約の版。 */
    private record Form(long expectedVersion, String kind, String detail) {}

    private static String showAmendment(Booking booking, Form form, String problem, Model model) {
        model.addAttribute("expectedVersion", form.expectedVersion());
        model.addAttribute("trackingNumber", booking.trackingNumber().value());
        model.addAttribute("handover", booking.afterPickup());
        model.addAttribute("selectedKind", form.kind());
        model.addAttribute("amendmentDetail", form.detail());
        model.addAttribute("amendmentProblem", problem);
        return AMENDMENT_VIEW;
    }

    private static String backToDetail(
            String trackingNumber, AmendmentRejection rejection, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute(PROBLEM, BookingViews.amendmentNotice(rejection));
        return redirectToDetail(trackingNumber);
    }

    private static String redirectToDetail(String trackingNumber) {
        // 追跡番号は形式を確かめた値（予約が見つかった表記）だけがここに来る
        return "redirect:" + BASE_PATH + "/" + trackingNumber;
    }
}
