package com.example.cargotracker.identity.application.internal.queryservices;

import com.example.cargotracker.identity.application.internal.outboundservices.acl.BookingPartyLookup;
import com.example.cargotracker.identity.application.internal.outboundservices.acl.ConsigneeTrackingLookup;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryResult.Attempt;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.identity.domain.model.valueobjects.InvitableBooking;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.Role;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * 荷受人の追跡の照会（C-11。US-10 AC1〜AC5。BR-07。W14 の Bolt 93）。追跡番号から予約を引き、**受諾済みの参照許可**がある予約の追跡だけを、
 * 開示範囲（{@code DisclosureScope}）の項目で返す。許可は照会のたびに DB から引き、荷受人の session に写しを持たない（取消しの直後から、
 * ログイン中の荷受人も照会できない。IA-INV-06）。判断はこのサービスで行い、画面の非表示に頼らない（PV-01）。
 *
 * <p>照会できない理由（存在しない追跡番号・許可のない予約・招待中・取消し済み・期限切れ・ほかの企業）は 1 つの結果
 * （{@link ConsigneeTrackingInquiryResult.Unavailable}）にまとめ、予約があるかを知らせない。予約があるのに許可がないときだけ、範囲外の試行として
 * 記録する対象を返し（取り消された許可があればその許可として）、監査記録の書込みは呼び手（画面の部品）がトランザクションの外で行う。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code IdentityConfiguration} が担う。
 */
@Service
public class ConsigneeTrackingInquiryService {

    private final BookingPartyLookup bookings;
    private final AccessGrantRepository grants;
    private final ConsigneeTrackingLookup tracking;

    public ConsigneeTrackingInquiryService(
            BookingPartyLookup bookings, AccessGrantRepository grants, ConsigneeTrackingLookup tracking) {
        this.bookings = bookings;
        this.grants = grants;
        this.tracking = tracking;
    }

    /**
     * 追跡番号で照会する。
     *
     * @param actor 照会する荷受人
     * @param trackingNumber 入力された追跡番号（前後の空白は取り除く。空なら照会できない）
     */
    public ConsigneeTrackingInquiryResult inquire(AuthenticatedActor actor, String trackingNumber) {
        if (!actor.hasRole(Role.CONSIGNEE)) {
            return new ConsigneeTrackingInquiryResult.Forbidden();
        }
        String number = trackingNumber == null ? "" : trackingNumber.strip();
        if (number.isEmpty()) {
            return unavailable(new Attempt.NotRecorded());
        }
        Optional<InvitableBooking> booking = bookings.find(number);
        if (booking.isEmpty()) {
            return unavailable(new Attempt.NotRecorded());
        }
        InvitableBooking found = booking.get();
        Optional<AccessGrant> open = grants.findOpen(found.bookingId(), actor.companyId());
        if (open.isPresent() && open.get().status() == AccessGrantStatus.ACTIVE) {
            return disclose(found);
        }
        if (open.isPresent()) {
            return unavailable(new Attempt.OnBooking(found.trackingNumber()));
        }
        Optional<AccessGrant> revoked = grants.findLatestRevoked(found.bookingId(), actor.companyId());
        return unavailable(revoked.<Attempt>map(grant -> new Attempt.OnRevokedGrant(grant.id()))
                .orElseGet(() -> new Attempt.OnBooking(found.trackingNumber())));
    }

    private ConsigneeTrackingInquiryResult disclose(InvitableBooking booking) {
        Optional<DisclosedTracking> disclosed = tracking.find(booking.bookingId());
        return disclosed
                .<ConsigneeTrackingInquiryResult>map(ConsigneeTrackingInquiryResult.Disclosed::new)
                .orElseGet(() -> new ConsigneeTrackingInquiryResult.NotStarted(booking.trackingNumber()));
    }

    private static ConsigneeTrackingInquiryResult unavailable(Attempt attempt) {
        return new ConsigneeTrackingInquiryResult.Unavailable(attempt);
    }
}
