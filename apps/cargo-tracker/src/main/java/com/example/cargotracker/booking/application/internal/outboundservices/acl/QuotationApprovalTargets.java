package com.example.cargotracker.booking.application.internal.outboundservices.acl;

import com.example.cargotracker.quotation.interfaces.api.AwaitingApprovalQuotation;
import com.example.cargotracker.quotation.interfaces.api.AwaitingApprovalQuotationQuery;
import com.example.cargotracker.shared.domain.CompanyId;
import java.util.OptionalInt;

/** 腐敗防止層。見積りの公開 API（荷主の承認を待つ見積りの照会）を呼び、見積りの型をこの層の外に出さない（ADR-001・016。D-203。Bolt 121-2）。 */
public class QuotationApprovalTargets {

    private final AwaitingApprovalQuotationQuery query;

    public QuotationApprovalTargets(AwaitingApprovalQuotationQuery query) {
        this.query = query;
    }

    /**
     * 荷主がいま承認できる見積りの見積り番号。
     *
     * @param transportRequestNumber 見積りの業務番号
     * @param shipperCompanyId 荷主企業
     * @return 見積り番号。承認できる見積りがなければ空
     */
    public OptionalInt find(String transportRequestNumber, CompanyId shipperCompanyId) {
        return query.find(transportRequestNumber, shipperCompanyId.value())
                .map(AwaitingApprovalQuotation::quotationNo)
                .map(OptionalInt::of)
                .orElseGet(OptionalInt::empty);
    }
}
