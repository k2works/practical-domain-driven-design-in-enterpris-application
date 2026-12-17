package com.example.cargotracker.identity.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.cargotracker.identity.application.internal.outboundservices.acl.BookingPartyLookup;
import com.example.cargotracker.identity.application.internal.outboundservices.acl.ConsigneeTrackingLookup;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryResult.Attempt;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.identity.domain.model.valueobjects.InvitableBooking;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 荷受人の追跡の照会（C-11。US-10 AC1〜AC5。W14 の Bolt 93）。受諾済みの許可があるときだけ開示し、照会できない理由は同じ結果にまとめる。 */
class ConsigneeTrackingInquiryServiceTest {

    private static final String NUMBER = "CTABCDEFGH2345";
    private static final CompanyId CONSIGNEE = new CompanyId(UUID.randomUUID());
    private static final CompanyId SHIPPER = new CompanyId(UUID.randomUUID());
    private static final UUID BOOKING = UUID.randomUUID();
    private static final UtcInstant AT = new UtcInstant(Instant.parse("2026-12-07T01:00:00Z"));

    private final BookingPartyLookup bookings = mock(BookingPartyLookup.class);
    private final AccessGrantRepository grants = mock(AccessGrantRepository.class);
    private final ConsigneeTrackingLookup tracking = mock(ConsigneeTrackingLookup.class);
    private final ConsigneeTrackingInquiryService service =
            new ConsigneeTrackingInquiryService(bookings, grants, tracking);

    private static AuthenticatedActor actor(CompanyId company, Role role) {
        return new AuthenticatedActor(new UserId(UUID.randomUUID()), company, Set.of(role), "荷受人 花子", "荷受人株式会社");
    }

    private static DisclosedTracking disclosed() {
        return new DisclosedTracking(
                NUMBER,
                Instant.parse("2026-12-20T00:00:00Z"),
                "輸送中",
                List.of(),
                Optional.empty(),
                false,
                false,
                Optional.empty());
    }

    private void bookingExists() {
        given(bookings.find(NUMBER)).willReturn(Optional.of(new InvitableBooking(BOOKING, NUMBER, SHIPPER, CONSIGNEE)));
    }

    private AccessGrant accepted() {
        AccessGrant grant = AccessGrant.invite(BOOKING, CONSIGNEE, new UserId(UUID.randomUUID()), AT);
        grant.accept(new UserId(UUID.randomUUID()), AT);
        return grant;
    }

    @Test
    void 受諾済みの許可があれば開示範囲の追跡を返し記録の対象はない() {
        bookingExists();
        given(grants.findOpen(BOOKING, CONSIGNEE)).willReturn(Optional.of(accepted()));
        given(tracking.find(BOOKING)).willReturn(Optional.of(disclosed()));

        ConsigneeTrackingInquiryResult result = service.inquire(actor(CONSIGNEE, Role.CONSIGNEE), NUMBER);

        assertThat(result).isEqualTo(new ConsigneeTrackingInquiryResult.Disclosed(disclosed()));
    }

    @Test
    void 受諾済みの許可があっても追跡の記録がまだなければ未開始を返す() {
        bookingExists();
        given(grants.findOpen(BOOKING, CONSIGNEE)).willReturn(Optional.of(accepted()));
        given(tracking.find(BOOKING)).willReturn(Optional.empty());

        assertThat(service.inquire(actor(CONSIGNEE, Role.CONSIGNEE), NUMBER))
                .isEqualTo(new ConsigneeTrackingInquiryResult.NotStarted(NUMBER));
    }

    @Test
    void 許可がなければ照会できず予約として記録する() {
        bookingExists();
        given(grants.findOpen(BOOKING, CONSIGNEE)).willReturn(Optional.empty());
        given(grants.findLatestRevoked(BOOKING, CONSIGNEE)).willReturn(Optional.empty());

        assertThat(service.inquire(actor(CONSIGNEE, Role.CONSIGNEE), NUMBER))
                .isEqualTo(unavailable(new Attempt.OnBooking(NUMBER)));
        verify(tracking, never()).find(any());
    }

    @Test
    void 招待中のままなら追跡を引かず予約として記録する() {
        bookingExists();
        given(grants.findOpen(BOOKING, CONSIGNEE))
                .willReturn(Optional.of(AccessGrant.invite(BOOKING, CONSIGNEE, new UserId(UUID.randomUUID()), AT)));

        assertThat(service.inquire(actor(CONSIGNEE, Role.CONSIGNEE), NUMBER))
                .isEqualTo(unavailable(new Attempt.OnBooking(NUMBER)));
        verify(tracking, never()).find(any());
    }

    @Test
    void 取り消された許可があればその許可として記録する() {
        bookingExists();
        AccessGrant revoked = accepted();
        revoked.revoke(new UserId(UUID.randomUUID()), AT);
        given(grants.findOpen(BOOKING, CONSIGNEE)).willReturn(Optional.empty());
        given(grants.findLatestRevoked(BOOKING, CONSIGNEE)).willReturn(Optional.of(revoked));

        assertThat(service.inquire(actor(CONSIGNEE, Role.CONSIGNEE), NUMBER))
                .isEqualTo(unavailable(new Attempt.OnRevokedGrant(revoked.id())));
        verify(tracking, never()).find(any());
    }

    @Test
    void ほかの荷受人企業は予約の荷受人でなく許可もなければ照会できず予約として記録する() {
        bookingExists();
        CompanyId other = new CompanyId(UUID.randomUUID());
        // 予約の荷受人の企業には受諾済みの許可がある。別の企業は、その許可では照会できない（許可を企業で引く）
        given(grants.findOpen(BOOKING, CONSIGNEE)).willReturn(Optional.of(accepted()));
        given(grants.findOpen(BOOKING, other)).willReturn(Optional.empty());
        given(grants.findLatestRevoked(BOOKING, other)).willReturn(Optional.empty());

        assertThat(service.inquire(actor(other, Role.CONSIGNEE), NUMBER))
                .isEqualTo(unavailable(new Attempt.OnBooking(NUMBER)));
        verify(grants).findOpen(BOOKING, other);
        verify(tracking, never()).find(any());
    }

    @Test
    void 存在しない追跡番号は同じ照会できない結果で記録しない() {
        given(bookings.find("CTZZZZZZZZ9999")).willReturn(Optional.empty());

        assertThat(service.inquire(actor(CONSIGNEE, Role.CONSIGNEE), "CTZZZZZZZZ9999"))
                .isEqualTo(unavailable(new Attempt.NotRecorded()));
        verify(grants, never()).findOpen(any(), any());
    }

    @Test
    void 空白だけの入力は予約を引かず記録しない() {
        assertThat(service.inquire(actor(CONSIGNEE, Role.CONSIGNEE), "  "))
                .isEqualTo(unavailable(new Attempt.NotRecorded()));
        assertThat(service.inquire(actor(CONSIGNEE, Role.CONSIGNEE), null))
                .isEqualTo(unavailable(new Attempt.NotRecorded()));
        verify(bookings, never()).find(any());
    }

    @Test
    void 追跡番号の前後の空白は取り除いて予約を引く() {
        bookingExists();
        given(grants.findOpen(BOOKING, CONSIGNEE)).willReturn(Optional.of(accepted()));
        given(tracking.find(BOOKING)).willReturn(Optional.of(disclosed()));

        assertThat(service.inquire(actor(CONSIGNEE, Role.CONSIGNEE), "  " + NUMBER + " "))
                .isInstanceOf(ConsigneeTrackingInquiryResult.Disclosed.class);
    }

    @Test
    void 荷受人の役割でなければ拒む() {
        assertThat(service.inquire(actor(CONSIGNEE, Role.SHIPPER), NUMBER))
                .isInstanceOf(ConsigneeTrackingInquiryResult.Forbidden.class);
        verify(bookings, never()).find(any());
    }

    private static ConsigneeTrackingInquiryResult unavailable(Attempt attempt) {
        return new ConsigneeTrackingInquiryResult.Unavailable(attempt);
    }
}
