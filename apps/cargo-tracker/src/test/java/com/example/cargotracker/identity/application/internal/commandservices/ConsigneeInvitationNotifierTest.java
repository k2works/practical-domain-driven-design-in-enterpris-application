package com.example.cargotracker.identity.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.cargotracker.identity.application.internal.outboundservices.acl.NotificationConsigneeInvitationMails;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyUserDirectory;
import com.example.cargotracker.identity.domain.model.valueobjects.CompanyUserContact;
import com.example.cargotracker.identity.domain.model.valueobjects.EmailAddress;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 荷受人の招待のメールの宛先の解決と送信（US-19 AC7。W14 の Bolt 91）。荷受人企業の利用中の利用者全員へ送り、失敗した宛先の数を返す。 */
class ConsigneeInvitationNotifierTest {

    private static final CompanyId CONSIGNEE = new CompanyId(UUID.randomUUID());
    private static final String BASE = "https://cargo.example";

    private final CompanyUserDirectory directory = mock(CompanyUserDirectory.class);
    private final NotificationConsigneeInvitationMails mails = mock(NotificationConsigneeInvitationMails.class);
    private final ConsigneeInvitationNotifier notifier = new ConsigneeInvitationNotifier(directory, mails, BASE);

    private final AccessGrant grant = AccessGrant.invite(
            UUID.randomUUID(),
            CONSIGNEE,
            new UserId(UUID.randomUUID()),
            new UtcInstant(Instant.parse("2026-12-07T01:00:00Z")));

    private static CompanyUserContact contact(String email) {
        return new CompanyUserContact(new UserId(UUID.randomUUID()), EmailAddress.of(email));
    }

    @Test
    void 荷受人企業の利用中の利用者全員へ受諾のリンク付きで送る() {
        CompanyUserContact first = contact("a@example.com");
        CompanyUserContact second = contact("b@example.com");
        given(directory.activeUsers(CONSIGNEE)).willReturn(List.of(first, second));
        given(mails.send(any(), any(), any(), any(), any())).willReturn(Optional.empty());

        assertThat(notifier.notify(grant)).isZero();

        String url = BASE + "/consignee/invitations/" + grant.id();
        verify(mails).send(grant.id(), first.userId(), first.email(), url, grant.validUntil());
        verify(mails).send(grant.id(), second.userId(), second.email(), url, grant.validUntil());
    }

    @Test
    void 送れなかった宛先があっても残りへ送り失敗した数を返す() {
        CompanyUserContact first = contact("a@example.com");
        CompanyUserContact second = contact("b@example.com");
        given(directory.activeUsers(CONSIGNEE)).willReturn(List.of(first, second));
        given(mails.send(any(), eq(first.userId()), any(), any(), any())).willReturn(Optional.of("SMTP の失敗"));
        given(mails.send(any(), eq(second.userId()), any(), any(), any())).willReturn(Optional.empty());

        assertThat(notifier.notify(grant)).isEqualTo(1);

        verify(mails).send(any(), eq(second.userId()), any(), any(), any());
    }

    @Test
    void 宛先がいなければ送らない() {
        given(directory.activeUsers(CONSIGNEE)).willReturn(List.of());

        assertThat(notifier.notify(grant)).isZero();

        verify(mails, never()).send(any(), any(), any(), any(), any());
    }
}
