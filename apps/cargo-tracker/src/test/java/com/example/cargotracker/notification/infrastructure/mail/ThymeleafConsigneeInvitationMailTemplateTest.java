package com.example.cargotracker.notification.infrastructure.mail;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.notification.domain.model.aggregates.OutgoingMail;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** 荷受人の招待のメールの文面（US-19 AC7。W14 の Bolt 91）。日本語と英語を 1 通に併記し、開示項目・有効期間・受諾の方法を示す。 */
class ThymeleafConsigneeInvitationMailTemplateTest {

    private static final String URL =
            "https://cargo.example/consignee/invitations/11111111-1111-1111-1111-111111111111";
    private static final UtcInstant EXPIRES = new UtcInstant(Instant.parse("2026-12-21T01:00:00Z"));

    private final OutgoingMail mail =
            new ThymeleafConsigneeInvitationMailTemplate().compose("hanako@example.com", URL, EXPIRES);

    @Test
    void 宛先と日英の件名を持つ() {
        assertThat(mail.to()).isEqualTo("hanako@example.com");
        assertThat(mail.subject()).contains("貨物の追跡の参照のご案内").contains("Invitation to view cargo tracking");
    }

    @Test
    void 日本語で開示項目と有効期間と受諾の方法を示す() {
        assertThat(mail.body())
                .contains("到着予定", "現在状態", "主要実績", "最終更新時刻")
                .contains("有効期限")
                .contains("ログインして")
                .contains(URL);
    }

    @Test
    void 英語で開示項目と有効期間と受諾の方法を示す() {
        assertThat(mail.body())
                .contains("estimated arrival", "current status", "key milestones", "last update")
                .contains("valid until")
                .contains("log in")
                .contains(URL);
    }

    @Test
    void 有効期限を日英の両方に同じ時刻で書き示さない項目は表示されないと伝える() {
        String expiry = MailTextTemplates.dateTime(EXPIRES);

        assertThat(mail.body().split(java.util.regex.Pattern.quote(expiry), -1)).hasSize(3);
        assertThat(mail.body()).contains("ほかの予約は表示されません", "other bookings are not shown");
    }
}
