package com.example.cargotracker.notification.domain.model.aggregates;

import com.example.cargotracker.shared.domain.UtcInstant;

/**
 * 荷受人の招待のメールの文面を組み立てるポート（US-19 AC7。W14 の Bolt 91）。実装は {@code notification.infrastructure.mail} の
 * Thymeleaf のテキストのテンプレート。日本語と英語を 1 通に併記する（利用者の言語の設定がないので。W14 計画 CP-4 の代替）。本文に予約の
 * 情報（料金・契約条件・書類）を書かない（BR-07、N-INV-01）。
 */
@FunctionalInterface
public interface ConsigneeInvitationMailTemplate {

    /**
     * 文面を組み立てる。
     *
     * @param to 宛先のメールアドレス
     * @param acceptanceUrl 受諾の画面のリンク
     * @param expiresAt 招待の期限
     */
    OutgoingMail compose(String to, String acceptanceUrl, UtcInstant expiresAt);
}
