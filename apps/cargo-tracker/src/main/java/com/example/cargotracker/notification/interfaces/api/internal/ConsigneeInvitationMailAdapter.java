package com.example.cargotracker.notification.interfaces.api.internal;

import com.example.cargotracker.notification.application.internal.commands.SendConsigneeInvitationMailCommand;
import com.example.cargotracker.notification.application.internal.commandservices.ConsigneeInvitationMailService;
import com.example.cargotracker.notification.application.internal.commandservices.MailDeliveryOutcome;
import com.example.cargotracker.notification.interfaces.api.ConsigneeInvitationMail;
import com.example.cargotracker.notification.interfaces.api.ConsigneeInvitationMailReceipt;
import com.example.cargotracker.notification.interfaces.api.ConsigneeInvitationMailRequest;
import org.springframework.stereotype.Component;

/**
 * 通知の公開 API（荷受人の招待のメール）のインバウンドアダプター（US-19 AC7。W14 の Bolt 91）。送信のサービスに委ね、結果を公開 API の
 * 結果の型に変える。通知の型は公開 API の外に出さない。
 */
@Component
public class ConsigneeInvitationMailAdapter implements ConsigneeInvitationMail {

    private final ConsigneeInvitationMailService service;

    public ConsigneeInvitationMailAdapter(ConsigneeInvitationMailService service) {
        this.service = service;
    }

    @Override
    public ConsigneeInvitationMailReceipt send(ConsigneeInvitationMailRequest request) {
        MailDeliveryOutcome outcome = service.send(new SendConsigneeInvitationMailCommand(
                request.grantId(),
                request.recipientUserId(),
                request.email(),
                request.acceptanceUrl(),
                request.expiresAt()));
        return switch (outcome) {
            case MailDeliveryOutcome.Sent _ -> new ConsigneeInvitationMailReceipt.Sent();
            case MailDeliveryOutcome.AlreadySent _ -> new ConsigneeInvitationMailReceipt.AlreadySent();
            case MailDeliveryOutcome.Failed(String reason) -> new ConsigneeInvitationMailReceipt.Failed(reason);
        };
    }
}
