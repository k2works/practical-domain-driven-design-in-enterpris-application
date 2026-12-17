package com.example.cargotracker.identity.interfaces.web;

import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeInvitationOutcome;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeInvitationService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationPage;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationQueryService;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosureScope;
import com.example.cargotracker.platform.web.DateTimeDisplay;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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
 * C-07 から開く荷受人の招待（US-19 AC1・AC3・AC5・AC6。W14 の Bolt 90）。荷主担当者だけ（{@code /customer/**}）。画面そのものが確かめる
 * 領域（BR-13）で、招待は取り消せる（Bolt 92）ので確認のチェックは置かない。開示項目と有効期間を示す。他社の予約の試行は 404 にする
 * （BR-07）。招待を発行したら C-07 の詳細へ戻して結果を示す（PRG）。
 */
@Controller
@RequestMapping(ConsigneeInvitationController.PATH)
public class ConsigneeInvitationController {

    static final String PATH = "/customer/bookings/{trackingNumber}/consignee-invitations/new";

    private static final String VIEW = "identity/consignee-invitations/new";
    private static final String DETAIL = "redirect:/customer/bookings/";

    /** 荷受人に示す開示項目（BR-07。US-19 AC2）。料金・契約条件・書類・ほかの予約は示さない。 */
    static final List<String> DISCLOSED_ITEMS = DisclosureScope.STANDARD.items();

    private final ConsigneeInvitationService commandService;
    private final ConsigneeInvitationQueryService queryService;

    private final IdentityOutOfScopeResponder outOfScope;

    public ConsigneeInvitationController(
            ConsigneeInvitationService commandService,
            ConsigneeInvitationQueryService queryService,
            IdentityOutOfScopeResponder outOfScope) {
        this.commandService = commandService;
        this.queryService = queryService;
        this.outOfScope = outOfScope;
    }

    /** 招待の画面。すでに招待か許可があれば、その状態を示す。 */
    @GetMapping
    public String show(@PathVariable String trackingNumber, AuthenticatedActor actor, Model model) {
        return render(page(trackingNumber, actor), model, null);
    }

    /** 予約の荷受人を招待する。 */
    @PostMapping
    public String invite(
            @PathVariable String trackingNumber,
            @RequestParam(defaultValue = "") String consigneeCompanyId,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        ConsigneeInvitationOutcome outcome = commandService.invite(
                actor, trackingNumber, parse(consigneeCompanyId).orElse(null));
        return switch (outcome) {
            case ConsigneeInvitationOutcome.Invited invited -> {
                redirectAttributes.addFlashAttribute("result", resultMessage(invited));
                yield DETAIL + trackingNumber;
            }
            case ConsigneeInvitationOutcome.AlreadyInvited(var existing) ->
                render(page(trackingNumber, actor), model, alreadyMessage(existing));
            case ConsigneeInvitationOutcome.NoRegisteredUser _ ->
                render(
                        page(trackingNumber, actor),
                        model,
                        "荷受人の企業に登録済みの利用者がいないため、招待を発行できません。システム管理者に、荷受人の企業の利用者の登録を依頼してください。");
            case ConsigneeInvitationOutcome.NotConsignee _ ->
                render(page(trackingNumber, actor), model, "指定された相手は、この予約の荷受人ではないため、招待を発行できません。");
            case ConsigneeInvitationOutcome.OutOfScope _ ->
                throw outOfScope.recordBookingAndNotFound(actor, trackingNumber);
            case ConsigneeInvitationOutcome.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case ConsigneeInvitationOutcome.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    private static String resultMessage(ConsigneeInvitationOutcome.Invited invited) {
        String base = "荷受人を招待しました。受諾の期限は " + expiry(invited.grant()) + " です（受諾されるまで予約は参照されません）。";
        if (invited.mailFailures() == 0) {
            return base + "招待のメールを荷受人の企業の利用者へ送りました。";
        }
        return base + invited.mailFailures() + " 件の宛先にはメールを送れませんでした。招待は発行済みです。";
    }

    private ConsigneeInvitationPage.Found page(String trackingNumber, AuthenticatedActor actor) {
        return switch (queryService.page(actor, trackingNumber)) {
            case ConsigneeInvitationPage.Found found -> found;
            case ConsigneeInvitationPage.OutOfScope _ ->
                throw outOfScope.recordBookingAndNotFound(actor, trackingNumber);
            case ConsigneeInvitationPage.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case ConsigneeInvitationPage.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    private static String render(ConsigneeInvitationPage.Found found, Model model, String problem) {
        model.addAttribute("trackingNumber", found.trackingNumber());
        model.addAttribute("consigneeCompanyId", found.consigneeCompanyId());
        model.addAttribute("consigneeCompanyName", found.consigneeCompanyName());
        model.addAttribute("disclosedItems", DISCLOSED_ITEMS);
        model.addAttribute("validityDays", AccessGrant.VALIDITY.toDays());
        found.existing().ifPresent(grant -> model.addAttribute("existing", existing(grant)));
        model.addAttribute("problem", problem);
        return VIEW;
    }

    private static ExistingGrant existing(AccessGrant grant) {
        return new ExistingGrant(
                grant.id(),
                statusLabel(grant.status()),
                expiry(grant),
                grant.status().isOpen());
    }

    private static String alreadyMessage(AccessGrant existing) {
        return "この予約の荷受人には、すでに" + statusLabel(existing.status()) + "の招待があるため、重ねて発行しませんでした。";
    }

    private static String statusLabel(AccessGrantStatus status) {
        return switch (status) {
            case INVITED -> "招待中（受諾待ち）";
            case ACTIVE -> "受諾済み（参照できる）";
            case REVOKED -> "取消し済み";
            case EXPIRED -> "期限切れ";
        };
    }

    private static String expiry(AccessGrant grant) {
        return DateTimeDisplay.customer(grant.validUntil().instant());
    }

    private static Optional<UUID> parse(String value) {
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }

    /** 画面に示す、すでにある招待か許可。 */
    public record ExistingGrant(UUID id, String status, String validUntil, boolean revocable) {}
}
