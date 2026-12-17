package com.example.cargotracker.notification.interfaces.api;

import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;
import java.util.UUID;

/**
 * 荷受人の招待のメールの要求（通知の公開 API。US-19 AC7。W14 の Bolt 91）。
 *
 * @param grantId 参照許可の ID（通知の {@code event_id} と {@code target_ref}。同じ許可の 2 回目の要求を見分ける）
 * @param recipientUserId 宛先の利用者の ID
 * @param email 宛先のメールアドレス
 * @param acceptanceUrl 受諾の画面のリンク（本文にだけ使い、記録しない）
 * @param expiresAt 招待の期限
 */
public record ConsigneeInvitationMailRequest(
        UUID grantId, UUID recipientUserId, String email, String acceptanceUrl, UtcInstant expiresAt) {

    public ConsigneeInvitationMailRequest {
        Objects.requireNonNull(grantId, "grantId");
        Objects.requireNonNull(recipientUserId, "recipientUserId");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(acceptanceUrl, "acceptanceUrl");
        Objects.requireNonNull(expiresAt, "expiresAt");
    }

    /** 受諾のリンクとメールアドレスを文字列に出さない（ログや例外の文に載せない）。 */
    @Override
    public String toString() {
        return "ConsigneeInvitationMailRequest[grantId=" + grantId + ", recipientUserId=" + recipientUserId
                + ", expiresAt=" + expiresAt + "]";
    }
}
