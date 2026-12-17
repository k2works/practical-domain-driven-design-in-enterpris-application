package com.example.cargotracker.identity.application.internal.queryservices;

import com.example.cargotracker.identity.application.internal.outboundservices.acl.BookingPartyLookup;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.Company;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.InvitableBooking;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * 荷受人の招待の画面に要る値の照会（US-19。W14 の Bolt 90）。予約の荷受人企業の名前と、すでにある招待や許可を返す。他社の予約は中身を
 * 返さず、存在しない予約と区別して呼び手に渡す（試行の記録のため。BR-07）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code IdentityConfiguration} が担う。
 */
@Service
public class ConsigneeInvitationQueryService {

    private final BookingPartyLookup bookings;
    private final AccessGrantRepository grants;
    private final CompanyRepository companies;
    private final Clock clock;

    public ConsigneeInvitationQueryService(
            BookingPartyLookup bookings, AccessGrantRepository grants, CompanyRepository companies, Clock clock) {
        this.bookings = bookings;
        this.grants = grants;
        this.companies = companies;
        this.clock = clock;
    }

    /** 招待の画面の値。 */
    public ConsigneeInvitationPage page(AuthenticatedActor actor, String trackingNumber) {
        if (!actor.hasRole(Role.SHIPPER)) {
            return new ConsigneeInvitationPage.Forbidden();
        }
        Optional<InvitableBooking> found = bookings.find(trackingNumber);
        if (found.isEmpty()) {
            return new ConsigneeInvitationPage.NotFound();
        }
        InvitableBooking booking = found.get();
        if (!booking.shipperCompanyId().equals(actor.companyId())) {
            return new ConsigneeInvitationPage.OutOfScope();
        }
        UtcInstant now = new UtcInstant(clock.instant());
        return new ConsigneeInvitationPage.Found(
                booking.trackingNumber(),
                booking.consigneeCompanyId().value(),
                companies
                        .findById(booking.consigneeCompanyId())
                        .map(Company::name)
                        .orElse("（企業名を確認できません）"),
                grants.findOpen(booking.bookingId(), booking.consigneeCompanyId())
                        .filter(grant -> grant.blocksNewInvitation(now)));
    }
}
