package com.example.cargotracker.identity.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.cargotracker.booking.interfaces.api.BookingParties;
import com.example.cargotracker.booking.interfaces.api.BookingPartyQuery;
import com.example.cargotracker.identity.application.internal.outboundservices.acl.BookingPartyLookup;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyUserDirectory;
import com.example.cargotracker.identity.domain.model.aggregates.DuplicateAccessGrantException;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionOperations;

/** 荷受人の招待（US-19 AC1・AC3・AC5・AC6。W14 の Bolt 90）。 */
class ConsigneeInvitationServiceTest {

    private static final String TRACKING = "CTABCDEFGH2345";
    private static final UUID BOOKING = UUID.fromString("00000000-0000-0000-0000-0000000b0001");
    private static final CompanyId SHIPPER_COMPANY =
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-00000000a001"));
    private static final CompanyId CONSIGNEE_COMPANY =
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-00000000c001"));
    private static final Instant NOW = Instant.parse("2026-12-07T01:00:00Z");

    private final BookingPartyQuery bookingQuery = mock(BookingPartyQuery.class);
    private final AccessGrantRepository grants = mock(AccessGrantRepository.class);
    private final CompanyUserDirectory directory = mock(CompanyUserDirectory.class);
    private final AuditRecordRepository audits = mock(AuditRecordRepository.class);
    private final ConsigneeInvitationNotifier notifier = mock(ConsigneeInvitationNotifier.class);
    private final ConsigneeInvitationService service = new ConsigneeInvitationService(
            new BookingPartyLookup(bookingQuery),
            grants,
            directory,
            audits,
            notifier,
            Clock.fixed(NOW, ZoneOffset.UTC),
            TransactionOperations.withoutTransaction());

    private static AuthenticatedActor actor(CompanyId company, Role role) {
        return new AuthenticatedActor(
                new UserId(UUID.fromString("00000000-0000-0000-0000-000000000101")),
                company,
                Set.of(role),
                "荷主 太郎",
                "荷主株式会社");
    }

    private void bookingExists() {
        given(bookingQuery.findByTrackingNumber(TRACKING))
                .willReturn(Optional.of(new BookingParties(BOOKING, TRACKING, SHIPPER_COMPANY, CONSIGNEE_COMPANY)));
    }

    private void consigneeHasUser() {
        given(directory.hasActiveUser(CONSIGNEE_COMPANY)).willReturn(true);
    }

    private ConsigneeInvitationOutcome invite(UUID consignee) {
        return service.invite(actor(SHIPPER_COMPANY, Role.SHIPPER), TRACKING, consignee);
    }

    @Test
    void 招待を発行したら荷受人企業の利用者へメールを送り送れなかった数を結果に持つ() {
        bookingExists();
        consigneeHasUser();
        given(grants.findOpen(BOOKING, CONSIGNEE_COMPANY)).willReturn(Optional.empty());
        given(notifier.notify(any())).willReturn(2);

        ConsigneeInvitationOutcome outcome = invite(CONSIGNEE_COMPANY.value());

        ConsigneeInvitationOutcome.Invited invited = (ConsigneeInvitationOutcome.Invited) outcome;
        verify(notifier).notify(invited.grant());
        assertThat(invited.mailFailures()).isEqualTo(2);
    }

    @Test
    void すでにある招待にはメールを送り直さない() {
        bookingExists();
        consigneeHasUser();
        AccessGrant existing = AccessGrant.invite(
                BOOKING,
                CONSIGNEE_COMPANY,
                new UserId(UUID.randomUUID()),
                new com.example.cargotracker.shared.domain.UtcInstant(NOW));
        given(grants.findOpen(BOOKING, CONSIGNEE_COMPANY)).willReturn(Optional.of(existing));

        invite(CONSIGNEE_COMPANY.value());

        verify(notifier, never()).notify(any());
    }

    @Test
    void 予約の荷受人を招待すると招待中の許可を作り監査記録に残す() {
        bookingExists();
        consigneeHasUser();
        given(grants.findOpen(BOOKING, CONSIGNEE_COMPANY)).willReturn(Optional.empty());

        ConsigneeInvitationOutcome outcome = invite(CONSIGNEE_COMPANY.value());

        assertThat(outcome).isInstanceOf(ConsigneeInvitationOutcome.Invited.class);
        AccessGrant grant = ((ConsigneeInvitationOutcome.Invited) outcome).grant();
        assertThat(grant.status()).isEqualTo(AccessGrantStatus.INVITED);
        assertThat(grant.bookingId()).isEqualTo(BOOKING);
        assertThat(grant.consigneeCompanyId()).isEqualTo(CONSIGNEE_COMPANY);
        assertThat(grant.validUntil().instant()).isEqualTo(NOW.plus(AccessGrant.VALIDITY));
        verify(grants).add(grant);
        ArgumentCaptor<AuditRecord> audit = ArgumentCaptor.forClass(AuditRecord.class);
        verify(audits).append(audit.capture());
        assertThat(audit.getValue().action()).isEqualTo(AuditAction.ACCESS_GRANT_INVITED);
        assertThat(audit.getValue().target().id()).isEqualTo(grant.id().toString());
    }

    @Test
    void 予約の荷受人と一致しない相手には発行せず予約の情報を返さない() {
        bookingExists();
        consigneeHasUser();

        ConsigneeInvitationOutcome outcome = invite(UUID.fromString("00000000-0000-0000-0000-00000000c999"));

        assertThat(outcome).isEqualTo(new ConsigneeInvitationOutcome.NotConsignee());
        verify(grants, never()).add(any());
        verify(audits, never()).append(any());
    }

    @Test
    void 指定先がないときも荷受人でないとして発行しない() {
        bookingExists();

        assertThat(invite(null)).isEqualTo(new ConsigneeInvitationOutcome.NotConsignee());
        verify(grants, never()).add(any());
    }

    @Test
    void 荷受人企業に利用者がいなければ発行しない() {
        bookingExists();
        given(directory.hasActiveUser(CONSIGNEE_COMPANY)).willReturn(false);

        assertThat(invite(CONSIGNEE_COMPANY.value())).isEqualTo(new ConsigneeInvitationOutcome.NoRegisteredUser());
        verify(grants, never()).add(any());
        verify(audits, never()).append(any());
    }

    @Test
    void 同じ予約と荷受人に有効な招待があれば重ねて発行せず既存を返す() {
        bookingExists();
        consigneeHasUser();
        AccessGrant existing = AccessGrant.invite(
                BOOKING,
                CONSIGNEE_COMPANY,
                new UserId(UUID.randomUUID()),
                new com.example.cargotracker.shared.domain.UtcInstant(NOW.minusSeconds(60)));
        given(grants.findOpen(BOOKING, CONSIGNEE_COMPANY)).willReturn(Optional.of(existing));

        assertThat(invite(CONSIGNEE_COMPANY.value()))
                .isEqualTo(new ConsigneeInvitationOutcome.AlreadyInvited(existing));
        verify(grants, never()).add(any());
        verify(audits, never()).append(any());
    }

    @Test
    void 期限を過ぎた古い招待は期限切れにして新しく招待する() {
        bookingExists();
        consigneeHasUser();
        AccessGrant old = AccessGrant.invite(
                BOOKING,
                CONSIGNEE_COMPANY,
                new UserId(UUID.randomUUID()),
                new com.example.cargotracker.shared.domain.UtcInstant(NOW.minus(AccessGrant.VALIDITY)));
        given(grants.findOpen(BOOKING, CONSIGNEE_COMPANY)).willReturn(Optional.of(old));
        given(grants.update(old, 0L)).willReturn(true);

        ConsigneeInvitationOutcome outcome = invite(CONSIGNEE_COMPANY.value());

        assertThat(outcome).isInstanceOf(ConsigneeInvitationOutcome.Invited.class);
        assertThat(old.status()).isEqualTo(AccessGrantStatus.EXPIRED);
        verify(grants).update(old, 0L);
    }

    @Test
    void 期限切れの古い招待を閉じる間に受諾側が先に閉じたときは読み直して新しく招待する() {
        bookingExists();
        consigneeHasUser();
        AccessGrant old = AccessGrant.invite(
                BOOKING,
                CONSIGNEE_COMPANY,
                new UserId(UUID.randomUUID()),
                new com.example.cargotracker.shared.domain.UtcInstant(NOW.minus(AccessGrant.VALIDITY)));
        // 1 回目は期限切れの招待が見え、閉じる更新が版で負ける。受諾側が先に EXPIRED にしたので、読み直すと開いた許可はない
        given(grants.findOpen(BOOKING, CONSIGNEE_COMPANY)).willReturn(Optional.of(old), Optional.empty());
        given(grants.update(old, 0L)).willReturn(false);

        assertThat(invite(CONSIGNEE_COMPANY.value())).isInstanceOf(ConsigneeInvitationOutcome.Invited.class);
        verify(grants).add(any());
    }

    @Test
    void 並行した招待で一意制約に当たったときは既存の状態を返す() {
        bookingExists();
        consigneeHasUser();
        AccessGrant winner = AccessGrant.invite(
                BOOKING,
                CONSIGNEE_COMPANY,
                new UserId(UUID.randomUUID()),
                new com.example.cargotracker.shared.domain.UtcInstant(NOW));
        given(grants.findOpen(BOOKING, CONSIGNEE_COMPANY))
                .willReturn(Optional.empty())
                .willReturn(Optional.of(winner));
        doThrow(new DuplicateAccessGrantException("重複", null)).when(grants).add(any());

        assertThat(invite(CONSIGNEE_COMPANY.value())).isEqualTo(new ConsigneeInvitationOutcome.AlreadyInvited(winner));
        verify(audits, never()).append(any());
    }

    @Test
    void 他社の荷主は他社の予約を招待できず試行の記録は呼び手が行う() {
        bookingExists();

        ConsigneeInvitationOutcome outcome = service.invite(
                actor(new CompanyId(UUID.fromString("00000000-0000-0000-0000-00000000a999")), Role.SHIPPER),
                TRACKING,
                CONSIGNEE_COMPANY.value());

        assertThat(outcome).isEqualTo(new ConsigneeInvitationOutcome.OutOfScope());
        verify(grants, never()).add(any());
    }

    @Test
    void 荷主担当者でない役割は招待できない() {
        ConsigneeInvitationOutcome outcome =
                service.invite(actor(SHIPPER_COMPANY, Role.SALES), TRACKING, CONSIGNEE_COMPANY.value());

        assertThat(outcome).isEqualTo(new ConsigneeInvitationOutcome.Forbidden());
        verify(bookingQuery, never()).findByTrackingNumber(any());
    }

    @Test
    void 予約がなければ見つからない() {
        given(bookingQuery.findByTrackingNumber(TRACKING)).willReturn(Optional.empty());

        assertThat(invite(CONSIGNEE_COMPANY.value())).isEqualTo(new ConsigneeInvitationOutcome.NotFound());
    }
}
