package com.example.cargotracker.identity.application.internal.outboundservices.acl;

import com.example.cargotracker.identity.domain.model.valueobjects.EmailAddress;
import com.example.cargotracker.notification.interfaces.api.ConsigneeInvitationMail;
import com.example.cargotracker.notification.interfaces.api.ConsigneeInvitationMailReceipt;
import com.example.cargotracker.notification.interfaces.api.ConsigneeInvitationMailRequest;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Optional;
import java.util.UUID;

/**
 * 通知の荷受人の招待のメール。腐敗防止層で、通知の公開 API（{@link ConsigneeInvitationMail}）を呼び、結果の型をこの層の外に出さない
 * （ADR-017。US-19 AC7。W14 の Bolt 91）。宛先は identity が渡す（通知は identity に依存しない）。
 */
public class NotificationConsigneeInvitationMails {

    private final ConsigneeInvitationMail consigneeInvitationMail;

    public NotificationConsigneeInvitationMails(ConsigneeInvitationMail consigneeInvitationMail) {
        this.consigneeInvitationMail = consigneeInvitationMail;
    }

    /**
     * 荷受人の招待のメールを 1 人に送る。許可の ID と宛先で冪等。
     *
     * @param grantId 参照許可の ID
     * @param userId 宛先の利用者
     * @param email 宛先のメールアドレス
     * @param acceptanceUrl 受諾の画面のリンク
     * @param expiresAt 招待の期限
     * @return 送れなかった理由。送った・すでに送ったなら空
     */
    public Optional<String> send(
            UUID grantId, UserId userId, EmailAddress email, String acceptanceUrl, UtcInstant expiresAt) {
        ConsigneeInvitationMailReceipt receipt = consigneeInvitationMail.send(
                new ConsigneeInvitationMailRequest(grantId, userId.value(), email.value(), acceptanceUrl, expiresAt));
        return switch (receipt) {
            case ConsigneeInvitationMailReceipt.Sent _, ConsigneeInvitationMailReceipt.AlreadySent _ ->
                Optional.empty();
            case ConsigneeInvitationMailReceipt.Failed failed -> Optional.of(failed.reason());
        };
    }
}
