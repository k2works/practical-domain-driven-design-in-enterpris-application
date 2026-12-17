package com.example.cargotracker.notification.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;
import java.util.UUID;

/**
 * 荷受人の招待のメールを送るコマンド（US-19 AC7。W14 の Bolt 91）。公開 API の要求を写したもの。
 *
 * @param grantId 参照許可の ID（通知の契機と対象）
 * @param recipientUserId 宛先の利用者の ID
 * @param email 宛先のメールアドレス
 * @param acceptanceUrl 受諾の画面のリンク（本文にだけ使い、記録しない）
 * @param expiresAt 招待の期限
 */
@Command
public record SendConsigneeInvitationMailCommand(
        UUID grantId, UUID recipientUserId, String email, String acceptanceUrl, UtcInstant expiresAt) {

    public SendConsigneeInvitationMailCommand {
        Objects.requireNonNull(grantId, "grantId");
        Objects.requireNonNull(recipientUserId, "recipientUserId");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(acceptanceUrl, "acceptanceUrl");
        Objects.requireNonNull(expiresAt, "expiresAt");
    }

    /** 受諾のリンクとメールアドレスを文字列に出さない。 */
    @Override
    public String toString() {
        return "SendConsigneeInvitationMailCommand[grantId=" + grantId + "]";
    }
}
