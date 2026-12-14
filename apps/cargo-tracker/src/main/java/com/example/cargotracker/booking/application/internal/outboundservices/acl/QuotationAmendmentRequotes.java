package com.example.cargotracker.booking.application.internal.outboundservices.acl;

import com.example.cargotracker.booking.application.internal.commands.RequoteAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequoteOutcome;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequote;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequoteRequest;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequoteResult;
import java.util.UUID;

/**
 * 見積りの公開 API（予約の変更の再見積り）を呼ぶ腐敗防止層（US-05 AC4。Bolt 100-2）。見積りの型は、この部品の外に出さない。予約の確定・変更の
 * トランザクションの中で呼ぶ（見積りの側が同じトランザクションに加わる）。
 */
public class QuotationAmendmentRequotes {

    private final AmendmentRequote requote;

    public QuotationAmendmentRequotes(AmendmentRequote requote) {
        this.requote = requote;
    }

    /**
     * 予約が合意している見積りを再見積りして提示する。
     *
     * @param transportRequestNumber 業務番号の表記
     * @param quotationId 置き換える（予約が合意している）見積りの ID
     * @param command 再見積りの入力
     * @return 再見積りの結果
     */
    public AmendmentRequoteOutcome requote(
            String transportRequestNumber, UUID quotationId, RequoteAmendmentCommand command) {
        return switch (requote.requote(new AmendmentRequoteRequest(
                transportRequestNumber,
                quotationId,
                command.lines().stream()
                        .map(line -> new AmendmentRequoteRequest.Line(
                                line.description(), line.amount(), line.contractReference()))
                        .toList(),
                command.currency(),
                command.expiresAt(),
                command.operator()))) {
            case AmendmentRequoteResult.Requoted requoted ->
                new AmendmentRequoteOutcome.Requoted(requoted.quotationNo());
            case AmendmentRequoteResult.Invalid invalid ->
                new AmendmentRequoteOutcome.Invalid(invalid.violations().stream()
                        .map(violation -> new AmendmentRequoteOutcome.Violation(
                                violation.item(), violation.reason(), violation.lineNo()))
                        .toList());
            case AmendmentRequoteResult.Rejected rejected ->
                new AmendmentRequoteOutcome.QuotationRefused(rejected.reason());
            case AmendmentRequoteResult.Conflict _ -> new AmendmentRequoteOutcome.Conflict();
            case AmendmentRequoteResult.NotFound _ -> new AmendmentRequoteOutcome.NotFound();
            case AmendmentRequoteResult.OutOfScope _ -> new AmendmentRequoteOutcome.OutOfScope();
        };
    }
}
