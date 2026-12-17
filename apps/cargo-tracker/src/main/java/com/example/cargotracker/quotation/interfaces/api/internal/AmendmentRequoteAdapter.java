package com.example.cargotracker.quotation.interfaces.api.internal;

import com.example.cargotracker.quotation.application.internal.commands.RequoteForAmendmentCommand;
import com.example.cargotracker.quotation.application.internal.commandservices.QuotationCommandService;
import com.example.cargotracker.quotation.application.internal.commandservices.RequotationOutcome;
import com.example.cargotracker.quotation.domain.model.valueobjects.Currency;
import com.example.cargotracker.quotation.domain.model.valueobjects.PricingLineInput;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationInput;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequote;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequoteRequest;
import com.example.cargotracker.quotation.interfaces.api.AmendmentRequoteResult;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 見積りの公開 API（予約の変更の再見積り）のインバウンドアダプター（US-05 AC4。Bolt 100-1）。予約の確定・変更のトランザクションの中で
 * だけ呼べる（{@code MANDATORY}）。公開 API の型をコマンドの入力に変え、結果を公開 API の型に変える。経路方針は旧版のものを入力に
 * 渡す（引き継ぐので使われない）。
 */
@Component
public class AmendmentRequoteAdapter implements AmendmentRequote {

    private final QuotationCommandService service;

    public AmendmentRequoteAdapter(QuotationCommandService service) {
        this.service = service;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AmendmentRequoteResult requote(AmendmentRequoteRequest request) {
        TransportRequestNumber number;
        try {
            number = TransportRequestNumber.parse(request.transportRequestNumber());
        } catch (IllegalArgumentException _) {
            return new AmendmentRequoteResult.NotFound();
        }
        QuotationInput input = new QuotationInput(
                request.lines().stream()
                        .map(line -> new PricingLineInput(line.description(), line.amount(), line.contractReference()))
                        .toList(),
                currencyOf(request.currency()),
                request.expiresAt(),
                List.of(),
                null,
                null);
        return toResult(service.requoteForAmendment(
                new RequoteForAmendmentCommand(number, new QuotationId(request.quotationId()), input),
                request.operator()));
    }

    private static Currency currencyOf(String name) {
        if (name == null) {
            return null;
        }
        try {
            return Currency.valueOf(name);
        } catch (IllegalArgumentException _) {
            return null;
        }
    }

    private static AmendmentRequoteResult toResult(RequotationOutcome outcome) {
        return switch (outcome) {
            case RequotationOutcome.Calculated calculated ->
                new AmendmentRequoteResult.Requoted(calculated.quotationNo());
            case RequotationOutcome.Invalid invalid ->
                new AmendmentRequoteResult.Invalid(invalid.violations().violations().stream()
                        .map(violation -> new AmendmentRequoteResult.Violation(
                                violation.item().name(), violation.reason().name(), violation.lineNo()))
                        .toList());
            case RequotationOutcome.Rejected rejected ->
                new AmendmentRequoteResult.Rejected(reasonOf(rejected.reason()));
            case RequotationOutcome.NotFound _ -> new AmendmentRequoteResult.NotFound();
            case RequotationOutcome.OutOfScope _ -> new AmendmentRequoteResult.OutOfScope();
            case RequotationOutcome.Conflict _ -> new AmendmentRequoteResult.Conflict();
        };
    }

    private static String reasonOf(QuotationRejection reason) {
        return switch (reason) {
            case TRANSPORT_REQUEST_NOT_QUOTING -> AmendmentRequoteResult.Rejected.TRANSPORT_REQUEST_NOT_BOOKED;
            case ROUTE_REDESIGN_REQUIRED -> AmendmentRequoteResult.Rejected.ROUTE_REDESIGN_REQUIRED;
            default -> AmendmentRequoteResult.Rejected.NOT_APPROVED;
        };
    }
}
