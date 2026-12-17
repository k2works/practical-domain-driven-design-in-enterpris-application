package com.example.cargotracker.booking.application.internal.eventhandlers;

import com.example.cargotracker.booking.application.internal.commandservices.AmendmentPricingCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.QuotationReassignmentOutcome;
import com.example.cargotracker.quotation.domain.events.QuotationApprovedByShipper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

/**
 * DE-04 荷主が見積りを承認した を購読し、料金に影響する変更で変更中の予約に、再承認された見積りを割り当てる（US-05 AC4。Bolt 100-2）。
 * 見積りの保存のコミットの後に、非同期で、新しいトランザクションの中で処理する。通常の荷主の承認（予約の確定の前）は予約がなく、何もしない。
 * 変更中でない・料金に影響しない予約への承認は、結果整合が崩れた手がかりとして警告のログを残して終える。技術の失敗は例外になり、発行の記録を
 * 未完了に残して再配信に任せる。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code BookingConfiguration} が担う。
 */
@Service
public class AmendmentQuotationReapprovalEventHandler {

    private static final Logger LOG = LoggerFactory.getLogger(AmendmentQuotationReapprovalEventHandler.class);

    private final AmendmentPricingCommandService service;

    public AmendmentQuotationReapprovalEventHandler(AmendmentPricingCommandService service) {
        this.service = service;
    }

    @ApplicationModuleListener
    public void on(QuotationApprovedByShipper event) {
        QuotationReassignmentOutcome outcome =
                service.assignReapprovedQuotation(event.transportRequestId(), event.quotationId(), event.approvedBy());
        if (outcome == QuotationReassignmentOutcome.NOT_UNDER_AMENDMENT
                || outcome == QuotationReassignmentOutcome.PRICE_NOT_AFFECTED) {
            LOG.warn(
                    "DE-04 で再承認された見積りを予約に割り当てなかった: 輸送要求 {}、見積り {}（番号 {}）、理由 {}",
                    event.transportRequestId(),
                    event.quotationId(),
                    event.quotationNo(),
                    outcome);
        }
    }
}
