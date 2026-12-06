package com.example.cargotracker.identity.application.internal.commandservices;

import com.example.cargotracker.identity.application.internal.outboundservices.acl.NotificationConsigneeInvitationMails;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyUserDirectory;
import com.example.cargotracker.identity.domain.model.valueobjects.CompanyUserContact;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 荷受人の招待のメールの宛先の解決と送信（US-19 AC7。W14 の Bolt 91。W14 計画 CP-91-3）。**荷受人企業の利用中の利用者全員**へ、受諾の画面
 * （C-12）のリンク付きで送る。送れなかった宛先があっても残りへ送り、失敗は例外にせず警告に残して、失敗した宛先の数を返す（記録は通知の側が
 * 持つ）。ログに出すのは許可の ID だけで、メールアドレスとリンクは出さない。招待の発行のトランザクションの外で呼ぶ。
 */
public class ConsigneeInvitationNotifier {

    /** 受諾の画面の URL の道（C-12）。 */
    static final String ACCEPTANCE_PATH =
            "/consignee/invitations/"; // NOSONAR S1075 画面（C-12）の道は URL の規約で、設定で変える値ではない（公開の base URL は設定から受ける）

    private static final Logger LOG = LoggerFactory.getLogger(ConsigneeInvitationNotifier.class);

    private final CompanyUserDirectory directory;
    private final NotificationConsigneeInvitationMails mails;
    private final String publicBaseUrl;

    public ConsigneeInvitationNotifier(
            CompanyUserDirectory directory, NotificationConsigneeInvitationMails mails, String publicBaseUrl) {
        this.directory = directory;
        this.mails = mails;
        this.publicBaseUrl = publicBaseUrl;
    }

    /**
     * 招待を荷受人企業の利用者全員へ知らせる。
     *
     * @return 送れなかった宛先の数
     */
    public int notify(AccessGrant grant) {
        String url = publicBaseUrl + ACCEPTANCE_PATH + grant.id();
        List<CompanyUserContact> recipients = directory.activeUsers(grant.consigneeCompanyId());
        int failed = 0;
        for (CompanyUserContact recipient : recipients) {
            if (mails.send(grant.id(), recipient.userId(), recipient.email(), url, grant.validUntil())
                    .isPresent()) {
                failed++;
            }
        }
        if (failed > 0) {
            LOG.warn("荷受人の招待のメールを送れなかった宛先がある: 許可 {} 件数 {}", grant.id(), failed);
        }
        return failed;
    }
}
