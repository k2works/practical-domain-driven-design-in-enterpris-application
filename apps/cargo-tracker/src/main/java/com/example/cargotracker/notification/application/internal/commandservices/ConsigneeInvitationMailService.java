package com.example.cargotracker.notification.application.internal.commandservices;

import com.example.cargotracker.notification.application.internal.commands.SendConsigneeInvitationMailCommand;
import com.example.cargotracker.notification.domain.model.aggregates.ConsigneeInvitationMailTemplate;
import com.example.cargotracker.notification.domain.model.aggregates.MailSender;
import com.example.cargotracker.notification.domain.model.aggregates.Notification;
import com.example.cargotracker.notification.domain.model.aggregates.NotificationRepository;
import com.example.cargotracker.notification.domain.model.valueobjects.NotificationKind;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 荷受人の招待のメールの送信のサービス（US-19 AC7。W14 の Bolt 91）。記録と送信と伏せ字は利用者の招待のメールと共有する
 * （{@link MailDelivery}）。許可の ID と宛先で冪等で、荷受人企業の利用者ごとに 1 通を送る。
 */
@Service
public class ConsigneeInvitationMailService {

    /** 通知に残す文面の言語（日本語と英語の併記）。 */
    static final String LOCALE = "ja-en";

    private final MailDelivery delivery;
    private final ConsigneeInvitationMailTemplate template;

    public ConsigneeInvitationMailService(
            NotificationRepository notifications,
            MailSender sender,
            ConsigneeInvitationMailTemplate template,
            Clock clock,
            TransactionTemplate transactionTemplate) {
        this.delivery = new MailDelivery(notifications, sender, clock, transactionTemplate);
        this.template = template;
    }

    /** 荷受人の招待のメールを送り、結果を記録する（種類は {@code CONSIGNEE_INVITATION}、対象は許可の ID）。 */
    public MailDeliveryOutcome send(SendConsigneeInvitationMailCommand command) {
        Notification pending = Notification.pending(
                command.grantId(),
                command.recipientUserId(),
                command.email(),
                NotificationKind.CONSIGNEE_INVITATION,
                command.grantId().toString(),
                LOCALE,
                delivery.now());
        return delivery.deliver(
                pending,
                () -> template.compose(command.email(), command.acceptanceUrl(), command.expiresAt()),
                MailDelivery.linkMasks(command.acceptanceUrl()));
    }
}
