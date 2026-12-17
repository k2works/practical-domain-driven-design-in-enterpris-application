package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * 荷受人の招待の画面（C-12。US-19 AC2。W14 の Bolt 91）の画面の層のステップ。荷受人の企業の利用者と受諾待ちの招待は、テストの準備として
 * 用意する（招待の発行は荷主の画面と業務ルール層で確かめる）。キー操作だけで一覧・詳細・受諾へ進み、各画面でアクセシビリティの自動検査をする。
 */
public class ConsigneeInvitationUiSteps {

    private final BrowserSession browser;
    private final UiUsers users;
    private final String baseUrl;

    public ConsigneeInvitationUiSteps(
            BrowserSession browser,
            UiUsers users,
            @LocalServerPort int port,
            @Value("${ui.base-url:}") String configuredBaseUrl) {
        this.browser = browser;
        this.users = users;
        this.baseUrl = configuredBaseUrl.isBlank() ? "http://localhost:" + port : configuredBaseUrl;
    }

    private Page page() {
        return browser.page();
    }

    @前提("荷受人の企業の利用者に受諾待ちの招待が届いている")
    public void 受諾待ちの招待が届いている() {
        users.of(com.example.cargotracker.shared.domain.Role.CONSIGNEE);
        users.inviteConsigneeCompany();
    }

    @もし("荷受人が招待の一覧を開く")
    public void 招待の一覧を開く() {
        browser.navigate(baseUrl + "/consignee/invitations");
        assertThat(page().getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setLevel(1)))
                .containsText("Invitations");
        browser.checkAccessibility();
    }

    @もし("キー操作だけで招待の詳細を開く")
    public void キー操作だけで招待の詳細を開く() {
        page().locator("body").focus();
        Locator open = page().getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("開く / Open"));
        browser.tabUntilFocused(open);
        page().keyboard().press("Enter");
        assertThat(page().locator("#disclosed-items")).isVisible();
        browser.checkAccessibility();
    }

    @ならば("招待の詳細に開示される 4 項目と有効期限と受諾の操作が示され予約の情報は示されない")
    public void 受諾の前の詳細() {
        assertThat(page().locator("#disclosed-items")).containsText("到着予定");
        assertThat(page().locator("#disclosed-items")).containsText("現在状態");
        assertThat(page().locator("#disclosed-items")).containsText("主要実績");
        assertThat(page().locator("#disclosed-items")).containsText("最終更新時刻");
        assertThat(page().locator("#valid-until")).not().isEmpty();
        assertThat(page().locator("main")).containsText("ほかの予約は表示されません");
        assertThat(page().locator("#tracking-number")).hasCount(0);
    }

    @もし("キー操作だけで招待を受諾する")
    public void キー操作だけで受諾する() {
        browser.tabUntilFocused(
                page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("受諾する / Accept")));
        page().keyboard().press("Enter");
        // 送信の前後で URL が同じなので、URL では待てない。結果の通知が出るのを待ってから検査する
        assertThat(page().getByRole(AriaRole.STATUS).first()).isVisible();
        browser.checkAccessibility();
    }

    @もし("荷主担当者が招待を取り消す")
    public void 荷主担当者が招待を取り消す() {
        users.revokeConsigneeInvitations();
    }

    @もし("荷受人がログインしたまま同じ画面を開き直す")
    public void ログインしたまま開き直す() {
        page().reload();
        assertThat(page().locator("#invitation-revoked")).isVisible();
        browser.checkAccessibility();
    }

    @ならば("取り消された旨が示され予約の追跡は示されない")
    public void 取り消された旨が示される() {
        assertThat(page().locator("#invitation-revoked")).containsText("この招待は取り消されました");
        assertThat(page().locator("#invitation-revoked")).containsText("This invitation has been revoked");
        assertThat(page().locator("#accepted-notice")).hasCount(0);
        assertThat(page().locator("#tracking-number")).hasCount(0);
        assertThat(page().locator("#disclosed-items")).hasCount(0);
    }

    @ならば("招待は受諾済みになり受諾の結果が示される")
    public void 受諾済みになる() {
        assertThat(page().locator("#accepted-notice")).containsText("受諾済みです");
        assertThat(page().getByRole(AriaRole.STATUS).first()).containsText("招待を受諾しました");
        assertThat(page().locator("#disclosed-items")).hasCount(0);
    }
}
