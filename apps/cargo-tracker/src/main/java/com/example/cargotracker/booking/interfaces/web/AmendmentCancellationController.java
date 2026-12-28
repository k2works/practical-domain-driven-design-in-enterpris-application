package com.example.cargotracker.booking.interfaces.web;

import com.example.cargotracker.booking.application.internal.commands.CancelAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCancellationCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCancellationOutcome;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentCancellationRefusal;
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
 * S-24 の変更中の予約を、変更前の合意のまま確定済みに戻す取りやめの操作（US-05 AC4、B-INV-09。Bolt 101-1、D-195）。取りやめられるのは
 * 担当企業の営業担当者だけで（URL の認可は {@code /staff/**} の定め）、担当の外の予約は存在しない予約と同じ 404 にして試行を記録する。
 * 結果は予約の詳細に戻って示す（PRG）。
 */
@Controller
@RequestMapping("/staff/bookings/{trackingNumber}/amendment-cancellation")
public class AmendmentCancellationController {

    /** 確認のチェックが入ったときの値（取りやめの画面のチェックボックスの value。D-203）。 */
    private static final String CONFIRMED = "yes";

    private final AmendmentCancellationCommandService commandService;
    private final BookingOutOfScopeResponder outOfScope;

    public AmendmentCancellationController(
            AmendmentCancellationCommandService commandService, BookingOutOfScopeResponder outOfScope) {
        this.commandService = commandService;
        this.outOfScope = outOfScope;
    }

    @PostMapping
    public String cancel(
            @PathVariable String trackingNumber,
            @RequestParam long expectedVersion,
            @RequestParam(required = false) String confirm,
            AuthenticatedActor actor,
            RedirectAttributes redirectAttributes) {
        // 取りやめは取り消せないので、確認のチェックが無い送信は何もしない（D-203。Bolt 121-1）
        if (!CONFIRMED.equals(confirm)) {
            redirectAttributes.addFlashAttribute("problem", "取りやめると取り消せないことを確かめて、チェックを入れてください");
            return redirectToDetail(trackingNumber);
        }
        switch (commandService.cancel(new CancelAmendmentCommand(trackingNumber, expectedVersion, actor))) {
            case AmendmentCancellationOutcome.Cancelled _ ->
                redirectAttributes.addFlashAttribute("result", "変更を取りやめ、予約を変更前の合意のまま確定済みに戻しました");
            case AmendmentCancellationOutcome.Rejected(AmendmentCancellationRefusal refusal) ->
                redirectAttributes.addFlashAttribute("problem", message(refusal));
            case AmendmentCancellationOutcome.Stale _ ->
                redirectAttributes.addFlashAttribute("problem", BookingViews.STALE_NOTICE);
            case AmendmentCancellationOutcome.OutOfScope _ ->
                throw outOfScope.recordBookingAndNotFound(actor, trackingNumber);
            case AmendmentCancellationOutcome.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case AmendmentCancellationOutcome.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        // 追跡番号は、コマンドが予約を見つけた表記だけがここに来る
        return redirectToDetail(trackingNumber);
    }

    private static String redirectToDetail(String trackingNumber) {
        return "redirect:/staff/bookings/" + trackingNumber;
    }

    private static String message(AmendmentCancellationRefusal refusal) {
        return switch (refusal) {
            case NOT_UNDER_AMENDMENT -> "この予約は変更中ではありません";
        };
    }
}
