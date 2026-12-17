package com.example.cargotracker.booking.interfaces.web;

import com.example.cargotracker.booking.application.internal.commands.ConfirmAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentConfirmationOutcome;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentConfirmationRefusal;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * S-24 の変更中の予約を確定済みに戻す操作（US-05 AC4、B-INV-01・09。Bolt 99-1）。確定できるのは担当企業の営業担当者だけで（URL の認可は
 * {@code /staff/**} の定め）、担当の外の予約は存在しない予約と同じ 404 にして試行を記録する。結果は予約の詳細に戻って示す（PRG）。
 */
@Controller
@RequestMapping("/staff/bookings/{trackingNumber}/amendment-confirmation")
public class AmendmentConfirmationController {

    private final AmendmentCommandService commandService;
    private final BookingOutOfScopeResponder outOfScope;

    public AmendmentConfirmationController(
            AmendmentCommandService commandService, BookingOutOfScopeResponder outOfScope) {
        this.commandService = commandService;
        this.outOfScope = outOfScope;
    }

    @PostMapping
    public String confirm(
            @PathVariable String trackingNumber,
            @RequestParam long expectedVersion,
            AuthenticatedActor actor,
            RedirectAttributes redirectAttributes) {
        switch (commandService.confirmAmendment(new ConfirmAmendmentCommand(trackingNumber, expectedVersion, actor))) {
            case AmendmentConfirmationOutcome.Confirmed _ ->
                redirectAttributes.addFlashAttribute("result", "変更を確定し、予約を確定済みに戻しました");
            case AmendmentConfirmationOutcome.Rejected(AmendmentConfirmationRefusal refusal) ->
                redirectAttributes.addFlashAttribute("problem", message(refusal));
            case AmendmentConfirmationOutcome.Stale _ ->
                redirectAttributes.addFlashAttribute("problem", BookingViews.STALE_NOTICE);
            case AmendmentConfirmationOutcome.OutOfScope _ ->
                throw outOfScope.recordBookingAndNotFound(actor, trackingNumber);
            case AmendmentConfirmationOutcome.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case AmendmentConfirmationOutcome.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        // 追跡番号は、コマンドが予約を見つけた表記だけがここに来る
        return "redirect:/staff/bookings/" + trackingNumber;
    }

    private static String message(AmendmentConfirmationRefusal refusal) {
        return switch (refusal) {
            case NOT_UNDER_AMENDMENT -> "この予約は変更中ではありません";
            case ROUTE_NOT_RESOLVED -> "経路の再設計の確定がまだ届いていないため、確定できません";
            case PRICE_NOT_RESOLVED -> "料金の再見積りと荷主の再承認が済んでいないため、確定できません";
        };
    }
}
