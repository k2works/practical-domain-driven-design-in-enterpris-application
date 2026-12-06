package com.example.cargotracker.identity.interfaces.web;

import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeRevocationOutcome;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeRevocationService;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 荷受人の招待の取消し（US-19 AC4。W14 の Bolt 92）。C-09 の「すでにある招待」から取り消す。荷主担当者だけ（{@code /customer/**}）。
 * 取消しは確認のチェックを経る（取り消すとただちに荷受人が参照できなくなるため）。他社の予約と、自社の予約のものではない許可の
 * 試行は 404 にして記録する（BR-07）。取り消したら C-07 の詳細へ戻して結果を示す（PRG）。
 */
@Controller
@RequestMapping(ConsigneeRevocationController.PATH)
public class ConsigneeRevocationController {

    static final String PATH = "/customer/bookings/{trackingNumber}/consignee-invitations/{grantId}/revocation";

    private static final String DETAIL = "redirect:/customer/bookings/";
    private static final String INVITATION = "redirect:/customer/bookings/%s/consignee-invitations/new";

    private final ConsigneeRevocationService service;
    private final IdentityOutOfScopeResponder outOfScope;

    public ConsigneeRevocationController(ConsigneeRevocationService service, IdentityOutOfScopeResponder outOfScope) {
        this.service = service;
        this.outOfScope = outOfScope;
    }

    /** 参照許可を取り消す。 */
    @PostMapping
    public String revoke(
            @PathVariable String trackingNumber,
            @PathVariable UUID grantId,
            @RequestParam(defaultValue = "") String confirm,
            AuthenticatedActor actor,
            RedirectAttributes redirectAttributes) {
        if (!"yes".equals(confirm)) {
            redirectAttributes.addFlashAttribute("problem", "取り消すには、確認のチェックを入れてください。");
            return INVITATION.formatted(trackingNumber);
        }
        return switch (service.revoke(actor, trackingNumber, grantId)) {
            case ConsigneeRevocationOutcome.Revoked _ -> {
                redirectAttributes.addFlashAttribute("result", "荷受人の招待を取り消しました。荷受人は、この予約を参照できなくなりました。");
                yield DETAIL + trackingNumber;
            }
            case ConsigneeRevocationOutcome.AlreadyClosed(var status) -> {
                redirectAttributes.addFlashAttribute("result", "この招待はすでに" + closedLabel(status) + "のため、取り消しませんでした。");
                yield DETAIL + trackingNumber;
            }
            case ConsigneeRevocationOutcome.OutOfScopeBooking _ ->
                throw outOfScope.recordBookingAndNotFound(actor, trackingNumber);
            case ConsigneeRevocationOutcome.OutOfScopeGrant _ ->
                throw outOfScope.recordGrantAndNotFound(actor, grantId);
            case ConsigneeRevocationOutcome.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case ConsigneeRevocationOutcome.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    private static String closedLabel(AccessGrantStatus status) {
        return status == AccessGrantStatus.REVOKED ? "取消し済み" : "期限切れ";
    }
}
