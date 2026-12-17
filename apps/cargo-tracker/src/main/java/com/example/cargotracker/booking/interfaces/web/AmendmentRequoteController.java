package com.example.cargotracker.booking.interfaces.web;

import com.example.cargotracker.booking.application.internal.commands.RequoteAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentPricingCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequoteOutcome;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * S-24 の料金に影響する変更の再見積り（US-05 AC4、B-INV-09・10。Bolt 100-2）。営業担当者が新しい料金明細・通貨・有効期限を入力して、
 * 予約が合意している見積りを置き換える新しい見積りを作って提示する（荷主の再承認を待つ）。担当の外の予約は存在しない予約と同じ 404 にして
 * 試行を記録する。結果は予約の詳細に戻って示す（PRG）。
 */
@Controller
@RequestMapping("/staff/bookings/{trackingNumber}/amendment-requote")
public class AmendmentRequoteController {

    private final AmendmentPricingCommandService commandService;
    private final BookingOutOfScopeResponder outOfScope;

    public AmendmentRequoteController(
            AmendmentPricingCommandService commandService, BookingOutOfScopeResponder outOfScope) {
        this.commandService = commandService;
        this.outOfScope = outOfScope;
    }

    @PostMapping
    public String requote(
            @PathVariable String trackingNumber,
            @RequestParam long expectedVersion,
            @RequestParam(defaultValue = "") List<String> description,
            @RequestParam(defaultValue = "") List<String> amount,
            @RequestParam(defaultValue = "") List<String> contractReference,
            @RequestParam(required = false) String currency,
            @RequestParam(defaultValue = "") String expiresAt,
            AuthenticatedActor actor,
            RedirectAttributes redirectAttributes) {
        AmendmentRequoteFormConverter form =
                AmendmentRequoteFormConverter.read(description, amount, contractReference, expiresAt);
        if (!form.problems().isEmpty()) {
            redirectAttributes.addFlashAttribute("problem", String.join("。", form.problems()));
            return "redirect:/staff/bookings/" + trackingNumber;
        }
        AmendmentRequoteOutcome outcome = commandService.requote(new RequoteAmendmentCommand(
                trackingNumber, expectedVersion, form.lines(), currency, form.expiresAt(), actor));
        switch (outcome) {
            case AmendmentRequoteOutcome.OutOfScope _ ->
                throw outOfScope.recordBookingAndNotFound(actor, trackingNumber);
            case AmendmentRequoteOutcome.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case AmendmentRequoteOutcome.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            default -> {
                AmendmentRequoteMessages.Notice notice = AmendmentRequoteMessages.notice(outcome);
                redirectAttributes.addFlashAttribute(notice.key(), notice.text());
            }
        } // 追跡番号は、コマンドが予約を見つけた表記だけがここに来る
        return "redirect:/staff/bookings/" + trackingNumber;
    }
}
