package com.example.cargotracker.identity.acceptance;

import com.example.cargotracker.notification.interfaces.api.ConsigneeInvitationMail;
import com.example.cargotracker.notification.interfaces.api.ConsigneeInvitationMailReceipt;
import com.example.cargotracker.notification.interfaces.api.ConsigneeInvitationMailRequest;
import java.util.ArrayList;
import java.util.List;

/**
 * 荷受人の招待のメールの代役（業務ルール層の受入シナリオ。US-19 AC7。W14 の Bolt 91）。通知の公開 API の要求を残す（文面の日本語と英語の併記は
 * 通知の側のテストが確かめる）。送信の失敗は {@link #failNext()} で作る。
 */
public final class RecordingConsigneeInvitationMail implements ConsigneeInvitationMail {

    private final List<ConsigneeInvitationMailRequest> sent = new ArrayList<>();
    private boolean failNext;

    @Override
    public ConsigneeInvitationMailReceipt send(ConsigneeInvitationMailRequest request) {
        if (failNext) {
            failNext = false;
            return new ConsigneeInvitationMailReceipt.Failed("SMTP の失敗");
        }
        sent.add(request);
        return new ConsigneeInvitationMailReceipt.Sent();
    }

    /** 次の 1 通を送れなかったことにする。 */
    public void failNext() {
        failNext = true;
    }

    /** 送った要求。 */
    public List<ConsigneeInvitationMailRequest> sent() {
        return List.copyOf(sent);
    }

    public void clear() {
        sent.clear();
        failNext = false;
    }
}
