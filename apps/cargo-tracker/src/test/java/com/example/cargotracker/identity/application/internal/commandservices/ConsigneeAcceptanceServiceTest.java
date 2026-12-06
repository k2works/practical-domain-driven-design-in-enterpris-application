package com.example.cargotracker.identity.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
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
import org.springframework.transaction.support.TransactionOperations;

/** 招待の受諾（US-19 AC2。W14 の Bolt 91）。 */
class ConsigneeAcceptanceServiceTest {

    private static final CompanyId CONSIGNEE_COMPANY = new CompanyId(UUID.randomUUID());
    private static final UtcInstant INVITED_AT = new UtcInstant(Instant.parse("2026-12-07T01:00:00Z"));

    private final AccessGrantRepository grants = mock(AccessGrantRepository.class);
    private final AuditRecordRepository audits = mock(AuditRecordRepository.class);
    private Instant now = Instant.parse("2026-12-08T01:00:00Z");
    private final ConsigneeAcceptanceService service = new ConsigneeAcceptanceService(
            grants,
            audits,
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

    private static AuthenticatedActor consignee(CompanyId company, Role role) {
        return new AuthenticatedActor(new UserId(UUID.randomUUID()), company, Set.of(role), "荷受人 花子", "荷受人株式会社");
    }

    private AccessGrant invited() {
        AccessGrant grant =
                AccessGrant.invite(UUID.randomUUID(), CONSIGNEE_COMPANY, new UserId(UUID.randomUUID()), INVITED_AT);
        given(grants.findById(grant.id())).willReturn(Optional.of(grant));
        given(grants.update(any(), org.mockito.ArgumentMatchers.anyLong())).willReturn(true);
        return grant;
    }

    @Test
    void 荷受人が受諾すると許可が有効になり受諾した利用者が残り監査記録に残る() {
        AccessGrant grant = invited();
        AuthenticatedActor actor = consignee(CONSIGNEE_COMPANY, Role.CONSIGNEE);

        ConsigneeAcceptanceOutcome outcome = service.accept(actor, grant.id());

        assertThat(outcome).isInstanceOf(ConsigneeAcceptanceOutcome.Accepted.class);
        assertThat(grant.status()).isEqualTo(AccessGrantStatus.ACTIVE);
        assertThat(grant.consigneeUserId()).contains(actor.userId());
        verify(grants).update(grant, 0L);
        ArgumentCaptor<AuditRecord> audit = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audits).append(audit.capture());
        assertThat(audit.getValue().action()).isEqualTo(AuditAction.ACCESS_GRANT_ACCEPTED);
    }

    @Test
    void 荷受人の役割でなければ拒む() {
        AccessGrant grant = invited();

        assertThat(service.accept(consignee(CONSIGNEE_COMPANY, Role.SHIPPER), grant.id()))
                .isInstanceOf(ConsigneeAcceptanceOutcome.Forbidden.class);

        assertThat(grant.status()).isEqualTo(AccessGrantStatus.INVITED);
        verify(audits, never()).append(any());
    }

    @Test
    void 許可がなければ見つからない() {
        assertThat(service.accept(consignee(CONSIGNEE_COMPANY, Role.CONSIGNEE), UUID.randomUUID()))
                .isInstanceOf(ConsigneeAcceptanceOutcome.NotFound.class);
    }

    @Test
    void 別の企業の荷受人は受諾できず担当範囲の外として返す() {
        AccessGrant grant = invited();

        assertThat(service.accept(consignee(new CompanyId(UUID.randomUUID()), Role.CONSIGNEE), grant.id()))
                .isInstanceOf(ConsigneeAcceptanceOutcome.OutOfScope.class);

        assertThat(grant.status()).isEqualTo(AccessGrantStatus.INVITED);
        verify(audits, never()).append(any());
    }

    @Test
    void 有効期間の同時刻の受諾は期限切れにして受諾しない() {
        AccessGrant grant = invited();
        now = grant.validUntil().instant();

        assertThat(service.accept(consignee(CONSIGNEE_COMPANY, Role.CONSIGNEE), grant.id()))
                .isInstanceOf(ConsigneeAcceptanceOutcome.Expired.class);

        assertThat(grant.status()).isEqualTo(AccessGrantStatus.EXPIRED);
        verify(audits, never()).append(any());
    }

    @Test
    void 有効期間の1秒前は受諾できる() {
        AccessGrant grant = invited();
        now = grant.validUntil().instant().minusSeconds(1);

        assertThat(service.accept(consignee(CONSIGNEE_COMPANY, Role.CONSIGNEE), grant.id()))
                .isInstanceOf(ConsigneeAcceptanceOutcome.Accepted.class);
    }

    @Test
    void すでに受諾済みなら重ねて受諾しない() {
        AccessGrant grant = invited();
        grant.accept(new UserId(UUID.randomUUID()), new UtcInstant(now));

        assertThat(service.accept(consignee(CONSIGNEE_COMPANY, Role.CONSIGNEE), grant.id()))
                .isInstanceOf(ConsigneeAcceptanceOutcome.AlreadyAccepted.class);

        verify(audits, never()).append(any());
    }

    @Test
    void 期限切れの招待は受諾できない() {
        AccessGrant grant = invited();
        grant.expire();

        assertThat(service.accept(consignee(CONSIGNEE_COMPANY, Role.CONSIGNEE), grant.id()))
                .isEqualTo(new ConsigneeAcceptanceOutcome.Closed(AccessGrantStatus.EXPIRED));
    }

    @Test
    void 受諾の途中で取り消されたら最新の状態で取消し済みを返し受諾の監査記録を書かない() {
        AccessGrant grant = invited();
        given(grants.update(any(), org.mockito.ArgumentMatchers.anyLong())).willReturn(false);
        AccessGrant latest = AccessGrant.reconstitute(
                grant.id(),
                grant.bookingId(),
                CONSIGNEE_COMPANY,
                null,
                AccessGrantStatus.REVOKED,
                grant.validUntil(),
                grant.invitedBy(),
                INVITED_AT,
                null,
                new UserId(UUID.randomUUID()),
                INVITED_AT,
                1);
        given(grants.findById(grant.id())).willReturn(Optional.of(grant), Optional.of(latest));

        assertThat(service.accept(consignee(CONSIGNEE_COMPANY, Role.CONSIGNEE), grant.id()))
                .isEqualTo(new ConsigneeAcceptanceOutcome.Closed(AccessGrantStatus.REVOKED));

        verify(audits, never()).append(any());
    }

    @Test
    void 同時に受諾されたら最新の状態で受諾済みを返し監査記録を重ねない() {
        AccessGrant grant = invited();
        given(grants.update(any(), org.mockito.ArgumentMatchers.anyLong())).willReturn(false);
        AccessGrant latest = AccessGrant.reconstitute(
                grant.id(),
                grant.bookingId(),
                CONSIGNEE_COMPANY,
                new UserId(UUID.randomUUID()),
                AccessGrantStatus.ACTIVE,
                grant.validUntil(),
                grant.invitedBy(),
                INVITED_AT,
                INVITED_AT,
                null,
                null,
                1);
        given(grants.findById(grant.id())).willReturn(Optional.of(grant), Optional.of(latest));

        assertThat(service.accept(consignee(CONSIGNEE_COMPANY, Role.CONSIGNEE), grant.id()))
                .isInstanceOf(ConsigneeAcceptanceOutcome.AlreadyAccepted.class);

        verify(audits, never()).append(any());
    }
}
