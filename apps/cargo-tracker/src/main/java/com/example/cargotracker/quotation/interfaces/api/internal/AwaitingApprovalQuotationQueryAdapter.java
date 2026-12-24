package com.example.cargotracker.quotation.interfaces.api.internal;

import com.example.cargotracker.quotation.application.internal.queryservices.QuotationQueryService;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.interfaces.api.AwaitingApprovalQuotation;
import com.example.cargotracker.quotation.interfaces.api.AwaitingApprovalQuotationQuery;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 見積りの公開 API（荷主の承認を待つ見積りの照会）のインバウンドアダプター（D-203。Bolt 121-2）。照会に委ね、結果を公開 API の型に変える。 */
@Component
public class AwaitingApprovalQuotationQueryAdapter implements AwaitingApprovalQuotationQuery {

    private final QuotationQueryService queryService;
    private final Clock clock;

    public AwaitingApprovalQuotationQueryAdapter(QuotationQueryService queryService, Clock clock) {
        this.queryService = queryService;
        this.clock = clock;
    }

    @Override
    public Optional<AwaitingApprovalQuotation> find(String transportRequestNumber, UUID shipperCompanyId) {
        return parse(transportRequestNumber)
                .flatMap(number -> queryService.findAwaitingApproval(
                        number, new CompanyId(shipperCompanyId), new UtcInstant(clock.instant())))
                .map(quotation -> new AwaitingApprovalQuotation(quotation.quotationNo()));
    }

    /** 形式の違う業務番号は見つからないものとして扱う（呼び手の表記は信頼しない）。 */
    private static Optional<TransportRequestNumber> parse(String text) {
        try {
            return Optional.of(TransportRequestNumber.parse(text));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
