package com.example.cargotracker.notification.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.notification.application.internal.commands.SendConsigneeInvitationMailCommand;
import com.example.cargotracker.notification.domain.model.aggregates.Notification;
import com.example.cargotracker.notification.domain.model.aggregates.OutgoingMail;
import com.example.cargotracker.notification.domain.model.valueobjects.NotificationKind;
import com.example.cargotracker.notification.domain.model.valueobjects.NotificationStatus;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 荷受人の招待のメールの送信のサービス（US-19 AC7。W14 の Bolt 91）。 */
class ConsigneeInvitationMailServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T01:00:00Z");

    private final NotificationTestDoubles.InMemoryNotifications notifications =
            new NotificationTestDoubles.InMemoryNotifications();
    private final NotificationTestDoubles.RecordingSender sender = new NotificationTestDoubles.RecordingSender();
    private final ConsigneeInvitationMailService service = new ConsigneeInvitationMailService(
            notifications,
            sender,
            (to, acceptanceUrl, expiresAt) -> new OutgoingMail(to, "件名", "本文 " + acceptanceUrl),
            Clock.fixed(NOW, ZoneOffset.UTC),
            new NotificationTestDoubles.ImmediateTransactions());

    private static SendConsigneeInvitationMailCommand command(UUID grantId, UUID recipient) {
        return new SendConsigneeInvitationMailCommand(
                grantId,
                recipient,
                "hanako@example.com",
                "https://cargo.example/consignee/invitations/" + grantId,
                new UtcInstant(NOW.plusSeconds(14 * 86_400L)));
    }

    @Test
    void 送れたら荷受人の招待として送信済みの通知を残し対象は許可の_ID() {
        SendConsigneeInvitationMailCommand command = command(UUID.randomUUID(), UUID.randomUUID());

        assertThat(service.send(command)).isEqualTo(new MailDeliveryOutcome.Sent());

        assertThat(sender.sent)
                .singleElement()
                .satisfies(mail -> assertThat(mail.body()).contains(command.acceptanceUrl()));
        Notification recorded =
                notifications.find(command.grantId(), command.recipientUserId()).orElseThrow();
        assertThat(recorded.kind()).isEqualTo(NotificationKind.CONSIGNEE_INVITATION);
        assertThat(recorded.status()).isEqualTo(NotificationStatus.SENT);
        assertThat(recorded.targetRef()).isEqualTo(command.grantId().toString());
    }

    @Test
    void 同じ許可と宛先の2回目は送らない() {
        SendConsigneeInvitationMailCommand command = command(UUID.randomUUID(), UUID.randomUUID());
        service.send(command);

        assertThat(service.send(command)).isEqualTo(new MailDeliveryOutcome.AlreadySent());
        assertThat(sender.sent).hasSize(1);
    }

    @Test
    void 同じ許可でも宛先が違えば別に送る() {
        UUID grant = UUID.randomUUID();

        service.send(command(grant, UUID.randomUUID()));
        service.send(command(grant, UUID.randomUUID()));

        assertThat(sender.sent).hasSize(2);
    }

    @Test
    void 送れなかったらリンクとメールアドレスを伏せて失敗を残す() {
        SendConsigneeInvitationMailCommand command = command(UUID.randomUUID(), UUID.randomUUID());
        sender.failure = new IllegalStateException("550 <hanako@example.com>: " + command.acceptanceUrl());

        assertThat(service.send(command)).isInstanceOf(MailDeliveryOutcome.Failed.class);

        Notification recorded =
                notifications.find(command.grantId(), command.recipientUserId()).orElseThrow();
        assertThat(recorded.status()).isEqualTo(NotificationStatus.FAILED);
        assertThat(recorded.failureReason().orElseThrow())
                .doesNotContain("hanako@example.com")
                .doesNotContain("/consignee/");
    }
}
