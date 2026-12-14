package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.application.internal.commands.RequoteAmendmentCommand;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationAmendmentRequotes;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequoteRefusal;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.aggregates.QuotationReassignmentChange;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.Role;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 料金に影響する変更で変更中になった予約の、再見積りと荷主の再承認の割当ての入力ポート（US-05 AC4、B-INV-08。Bolt 100-2）。
 * {@link #requote} は営業担当者が S-24 から依頼し、見積りの公開 API で再見積りして提示する。{@link #assignReapprovedQuotation} は荷主が
 * 再見積りを承認した DE-04 の listener が呼び、確定していない予約版を足す。どちらも予約の行を押さえてから判定する（集荷・引渡しの通知と
 * 直列にする）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code BookingConfiguration} が担う。
 */
@Service
public class AmendmentPricingCommandService {

    private static final Logger LOG = LoggerFactory.getLogger(AmendmentPricingCommandService.class);

    private final BookingRepository repository;
    private final QuotationAmendmentRequotes requotes;

    public AmendmentPricingCommandService(BookingRepository repository, QuotationAmendmentRequotes requotes) {
        this.repository = repository;
        this.requotes = requotes;
    }

    /**
     * 予約が合意している見積りを再見積りして提示する（営業担当者が担当企業の予約だけ。B-INV-10）。予約は変えない（再承認の DE-04 を
     * 受けるまで予約版は足さない）。見積りの操作が同じトランザクションで保存される。
     */
    @Transactional
    public AmendmentRequoteOutcome requote(RequoteAmendmentCommand command) {
        if (!command.operator().hasRole(Role.SALES)) {
            return new AmendmentRequoteOutcome.Forbidden();
        }
        Optional<Booking> found =
                TrackingNumber.parse(command.trackingNumber()).flatMap(repository::findByTrackingNumber);
        if (found.isEmpty()) {
            return new AmendmentRequoteOutcome.NotFound();
        }
        if (!command.operator().handlesCompany(found.get().shipperCompanyId())) {
            return new AmendmentRequoteOutcome.OutOfScope();
        }
        Booking locked = repository.findByIdForUpdate(found.get().id()).orElseThrow();
        if (locked.differsFrom(command.expectedVersion())) {
            return new AmendmentRequoteOutcome.Stale();
        }
        Optional<AmendmentRequoteRefusal> refusal = locked.requoteRefusal();
        if (refusal.isPresent()) {
            return new AmendmentRequoteOutcome.Refused(refusal.get());
        }
        return requotes.requote(locked.transportRequestNumber(), locked.agreedQuotationId(), command);
    }

    /**
     * 荷主が再承認した見積りを予約に割り当てる（DE-04 の listener が呼ぶ）。変更中の予約の、料金に影響する変更のときだけ、確定していない
     * 予約版を足す。通常の荷主の承認（予約の確定の前）は予約がないので何もしない。
     */
    @Transactional
    public QuotationReassignmentOutcome assignReapprovedQuotation(
            UUID transportRequestId, UUID quotationId, UUID approvedBy) {
        Objects.requireNonNull(transportRequestId, "transportRequestId");
        Optional<Booking> found = repository.findByTransportRequestIdForUpdate(transportRequestId);
        if (found.isEmpty()) {
            LOG.debug("再承認された見積りを割り当てる予約がない（予約を確定していない輸送要求）: 輸送要求 {}", transportRequestId);
            return QuotationReassignmentOutcome.BOOKING_NOT_FOUND;
        }
        return switch (found.get().assignReapprovedQuotation(quotationId, approvedBy)) {
            case QuotationReassignmentChange.Changed(Booking changed) -> {
                repository.saveQuotationReassignment(changed, approvedBy);
                yield QuotationReassignmentOutcome.REASSIGNED;
            }
            case QuotationReassignmentChange.Unchanged _ -> QuotationReassignmentOutcome.ALREADY_REASSIGNED;
            case QuotationReassignmentChange.Refused(var reason) ->
                switch (reason) {
                    case NOT_UNDER_AMENDMENT -> QuotationReassignmentOutcome.NOT_UNDER_AMENDMENT;
                    case PRICE_NOT_AFFECTED -> QuotationReassignmentOutcome.PRICE_NOT_AFFECTED;
                };
        };
    }
}
