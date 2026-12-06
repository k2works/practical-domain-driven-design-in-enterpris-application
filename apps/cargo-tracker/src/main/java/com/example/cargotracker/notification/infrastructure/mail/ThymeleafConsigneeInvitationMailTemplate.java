package com.example.cargotracker.notification.infrastructure.mail;

import com.example.cargotracker.notification.domain.model.aggregates.ConsigneeInvitationMailTemplate;
import com.example.cargotracker.notification.domain.model.aggregates.OutgoingMail;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Locale;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * 荷受人の招待のメールの文面（US-19 AC7。W14 の Bolt 91）。Thymeleaf のテキストのテンプレート
 * （{@code classpath:mail/consignee-invitation.txt}）に、日本語と英語を 1 通に併記する（エンジンと日時の書式は {@link MailTextTemplates}）。
 */
public final class ThymeleafConsigneeInvitationMailTemplate implements ConsigneeInvitationMailTemplate {

    /** 件名（日本語と英語の併記）。 */
    static final String SUBJECT = "【cargo-tracker】貨物の追跡の参照のご案内 / Invitation to view cargo tracking";

    private final SpringTemplateEngine engine = MailTextTemplates.engine();

    @Override
    public OutgoingMail compose(String to, String acceptanceUrl, UtcInstant expiresAt) {
        Context context = new Context(Locale.JAPANESE);
        context.setVariable("acceptanceUrl", acceptanceUrl);
        context.setVariable("expiresAt", MailTextTemplates.dateTime(expiresAt));
        return new OutgoingMail(to, SUBJECT, engine.process("consignee-invitation", context));
    }
}
