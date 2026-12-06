package com.example.cargotracker.notification.interfaces.api;

import java.util.Objects;

/** 荷受人の招待のメールの結果（通知の公開 API。US-19 AC7。W14 の Bolt 91）。利用者の招待のメールの結果と同じ形。 */
public sealed interface ConsigneeInvitationMailReceipt {

    /** 送った。 */
    record Sent() implements ConsigneeInvitationMailReceipt {}

    /** 同じ許可の ID と宛先の通知がすでにある（再配信・同時の要求。送らない）。 */
    record AlreadySent() implements ConsigneeInvitationMailReceipt {}

    /**
     * 送れなかった（送信の失敗を記録した）。
     *
     * @param reason 失敗の理由（調査用。利用者には示さない）
     */
    record Failed(String reason) implements ConsigneeInvitationMailReceipt {
        public Failed {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
