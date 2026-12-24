package com.example.cargotracker.booking.application.internal.queryservices;

import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationApprovalTargets;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import java.util.OptionalInt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 変更中の荷主の予約の詳細（C-07）を、荷主の承認の画面（C-17）へ導くための照会（D-203。Bolt 121-2）。料金の再見積りと荷主の再承認が残る変更中の予約
 * だけ、いま荷主が承認できる見積りの見積り番号を返す。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code BookingConfiguration} が担う。
 */
@Service
public class AmendmentApprovalLinkQueryService {

    private final QuotationApprovalTargets targets;

    public AmendmentApprovalLinkQueryService(QuotationApprovalTargets targets) {
        this.targets = targets;
    }

    /** 承認の画面へ導く見積り番号。料金の対応が残らない予約・承認できる見積りがない予約は空。 */
    @Transactional(readOnly = true)
    public OptionalInt find(Booking booking) {
        boolean awaitsPrice = booking.outstandingImpact()
                .filter(AmendmentImpact::priceAffected)
                .isPresent();
        return awaitsPrice
                ? targets.find(booking.transportRequestNumber(), booking.shipperCompanyId())
                : OptionalInt.empty();
    }
}
