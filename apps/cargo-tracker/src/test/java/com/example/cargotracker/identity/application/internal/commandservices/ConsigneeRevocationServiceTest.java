package com.example.cargotracker.identity.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.cargotracker.identity.application.internal.outboundservices.acl.BookingPartyLookup;
import com.example.cargotracker.identity.domain.events.AccessGrantRevoked;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.InvitableBooking;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionOperations;

/** 参照許可の取消し（US-19 AC4。IA-INV-06。W14 の Bolt 92）。 */
class ConsigneeRevocationServiceTest {

    private static final String TRACKING = "CTABCDEFGH2345";
    private static final CompanyId SHIPPER_COMPANY = new CompanyId(UUID.randomUUID());
    private static final CompanyId CONSIGNEE_COMPANY = new CompanyId(UUID.randomUUID());
    private static final UUID BOOKING = UUID.randomUUID();
    private static final UtcInstant INVITED_AT = new UtcInstant(Instant.parse("2026-12-07T01:00:00Z"));

    private final BookingPartyLookup bookings = mock(BookingPartyLookup.class);
    private final AccessGrantRepository grants = mock(AccessGrantRepository.class);
    private final AuditRecordRepository audits = mock(AuditRecordRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private Instant now = Instant.parse("2026-12-08T01:00:00Z");
    private final ConsigneeRevocationService service = new ConsigneeRevocationService(
            bookings,
            grants,
            audits,
            events,
            new Clock() {
                @Override
                public ZoneOffset getZone() {
                    return ZoneOffset.UTC;
                }

                @Override
                public Clock withZone(java.time.ZoneId zone) {
                    return this;
                }

                @Override
                public Instant instant() {
                    return now;
                }
            },
            TransactionOperations.withoutTransaction());

    private static AuthenticatedActor shipper(CompanyId company, Role role) {
        return new AuthenticatedActor(new UserId(UUID.randomUUID()), company, Set.of(role), "荷主 太郎", "荷主株式会社");
    }

    private AccessGrant open() {
        AccessGrant grant = AccessGrant.invite(BOOKING, CONSIGNEE_COMPANY, new UserId(UUID.randomUUID()), INVITED_AT);
        given(bookings.find(TRACKING))
                .willReturn(Optional.of(new InvitableBooking(BOOKING, TRACKING, SHIPPER_COMPANY, CONSIGNEE_COMPANY)));
        given(grants.findById(grant.id())).willReturn(Optional.of(grant));
        given(grants.update(any(), anyLong())).willReturn(true);
        return grant;
    }

    @Test
    void 荷主担当者が招待中の許可を取り消すと取消し済みになり監査記録とDE15が残る() {
        AccessGrant grant = open();

        ConsigneeRevocationOutcome outcome =
                service.revoke(shipper(SHIPPER_COMPANY, Role.SHIPPER), TRACKING, grant.id());

        assertThat(outcome).isEqualTo(new ConsigneeRevocationOutcome.Revoked(grant, AccessGrantStatus.INVITED));
        assertThat(grant.status()).isEqualTo(AccessGrantStatus.REVOKED);
        ArgumentCaptor<AuditRecord> audit = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audits).append(audit.capture());
        assertThat(audit.getValue().action()).isEqualTo(AuditAction.ACCESS_GRANT_REVOKED);
        ArgumentCaptor<AccessGrantRevoked> event = ArgumentCaptor.forClass(AccessGrantRevoked.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().grantId()).isEqualTo(grant.id());
        assertThat(event.getValue().bookingId()).isEqualTo(BOOKING);
        assertThat(event.getValue().consigneeCompanyId()).isEqualTo(CONSIGNEE_COMPANY.value());
    }

    @Test
    void 受諾済みの許可も取り消せる() {
        AccessGrant grant = open();
        grant.accept(
                new UserId(UUID.randomUUID()),
                new UtcInstant(INVITED_AT.instant().plusSeconds(60)));

        assertThat(service.revoke(shipper(SHIPPER_COMPANY, Role.SHIPPER), TRACKING, grant.id()))
                .isEqualTo(new ConsigneeRevocationOutcome.Revoked(grant, AccessGrantStatus.ACTIVE));
    }

    @Test
    void 荷主担当者でない役割は取り消せない() {
        AccessGrant grant = open();

        assertThat(service.revoke(shipper(SHIPPER_COMPANY, Role.SALES), TRACKING, grant.id()))
                .isInstanceOf(ConsigneeRevocationOutcome.Forbidden.class);
        assertThat(grant.status()).isEqualTo(AccessGrantStatus.INVITED);
        verify(audits, never()).append(any());
    }

    @Test
    void 他社の予約の許可は範囲外で取り消さない() {
        AccessGrant grant = open();

        assertThat(service.revoke(shipper(new CompanyId(UUID.randomUUID()), Role.SHIPPER), TRACKING, grant.id()))
                .isInstanceOf(ConsigneeRevocationOutcome.OutOfScopeBooking.class);
        assertThat(grant.status()).isEqualTo(AccessGrantStatus.INVITED);
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void 自社の予約のものではない許可の_IDは範囲外で取り消さない() {
        AccessGrant other =
                AccessGrant.invite(UUID.randomUUID(), CONSIGNEE_COMPANY, new UserId(UUID.randomUUID()), INVITED_AT);
        open();
        given(grants.findById(other.id())).willReturn(Optional.of(other));

        assertThat(service.revoke(shipper(SHIPPER_COMPANY, Role.SHIPPER), TRACKING, other.id()))
                .isInstanceOf(ConsigneeRevocationOutcome.OutOfScopeGrant.class);
        assertThat(other.status()).isEqualTo(AccessGrantStatus.INVITED);
    }

    @Test
    void 予約も許可もなければ見つからない() {
        given(bookings.find(TRACKING)).willReturn(Optional.empty());
        assertThat(service.revoke(shipper(SHIPPER_COMPANY, Role.SHIPPER), TRACKING, UUID.randomUUID()))
                .isInstanceOf(ConsigneeRevocationOutcome.NotFound.class);

        open();
        assertThat(service.revoke(shipper(SHIPPER_COMPANY, Role.SHIPPER), TRACKING, UUID.randomUUID()))
                .isInstanceOf(ConsigneeRevocationOutcome.NotFound.class);
    }

    @Test
    void すでに閉じた許可と有効期間を過ぎた招待は取り消さない() {
        AccessGrant revoked = open();
        revoked.revoke(new UserId(UUID.randomUUID()), INVITED_AT);
        assertThat(service.revoke(shipper(SHIPPER_COMPANY, Role.SHIPPER), TRACKING, revoked.id()))
                .isEqualTo(new ConsigneeRevocationOutcome.AlreadyClosed(AccessGrantStatus.REVOKED));

        AccessGrant overdue = open();
        now = overdue.validUntil().instant();
        assertThat(service.revoke(shipper(SHIPPER_COMPANY, Role.SHIPPER), TRACKING, overdue.id()))
                .isEqualTo(new ConsigneeRevocationOutcome.AlreadyClosed(AccessGrantStatus.EXPIRED));
        verify(audits, never()).append(any());
    }

    @Test
    void 取消しの途中で受諾されたら最新を読み直し受諾済みの許可を取り消す() {
        AccessGrant stale = open();
        AccessGrant latest = AccessGrant.reconstitute(
                stale.id(),
                BOOKING,
                CONSIGNEE_COMPANY,
                new UserId(UUID.randomUUID()),
                AccessGrantStatus.ACTIVE,
                stale.validUntil(),
                stale.invitedBy(),
                INVITED_AT,
                INVITED_AT,
                null,
                null,
                1);
        given(grants.update(any(), anyLong())).willReturn(false, true);
        given(grants.findById(stale.id())).willReturn(Optional.of(stale), Optional.of(latest));

        ConsigneeRevocationOutcome outcome =
                service.revoke(shipper(SHIPPER_COMPANY, Role.SHIPPER), TRACKING, stale.id());

        assertThat(outcome).isEqualTo(new ConsigneeRevocationOutcome.Revoked(latest, AccessGrantStatus.ACTIVE));
        assertThat(latest.status()).isEqualTo(AccessGrantStatus.REVOKED);
        verify(audits).append(any());
    }

    @Test
    void 取消しの途中で先に取り消されたら取り消し済みを返し重ねて残さない() {
        AccessGrant stale = open();
        AccessGrant latest = AccessGrant.reconstitute(
                stale.id(),
                BOOKING,
                CONSIGNEE_COMPANY,
                null,
                AccessGrantStatus.REVOKED,
                stale.validUntil(),
                stale.invitedBy(),
                INVITED_AT,
                null,
                new UserId(UUID.randomUUID()),
                INVITED_AT,
                1);
        given(grants.update(any(), anyLong())).willReturn(false);
        given(grants.findById(stale.id())).willReturn(Optional.of(stale), Optional.of(latest));

        assertThat(service.revoke(shipper(SHIPPER_COMPANY, Role.SHIPPER), TRACKING, stale.id()))
                .isEqualTo(new ConsigneeRevocationOutcome.AlreadyClosed(AccessGrantStatus.REVOKED));
        verify(audits, never()).append(any());
        verify(events, never()).publishEvent(any(Object.class));
    }
}
