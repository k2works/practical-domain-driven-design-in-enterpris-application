package com.example.cargotracker.notification.interfaces.api;

/**
 * 荷受人の招待のメール（通知の公開 API。US-19 AC7。W14 の Bolt 91）。荷受人企業の利用者に、参照許可の受諾の画面のリンクを含むメール 1 通を、
 * 呼ぶ側が渡した宛先へ送る。日本語と英語を 1 通に併記する。許可の ID と宛先で冪等で、同じ組の 2 回目は送らずに {@code AlreadySent} を返す。
 * 通知は宛先を自分で解決しない（identity に依存しない）。
 */
public interface ConsigneeInvitationMail {

    /**
     * 荷受人の招待のメールを送り、送信の結果を記録する。本文とリンクは記録しない。
     *
     * @param request 送る内容
     * @return 送信の結果。送信に失敗したときも例外にせず {@code Failed} で返す
     */
    ConsigneeInvitationMailReceipt send(ConsigneeInvitationMailRequest request);
}
