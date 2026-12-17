package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.example.cargotracker.booking.interfaces.api.BookingParties;
import com.example.cargotracker.booking.interfaces.api.BookingPartyQuery;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;

/**
 * 荷受人の招待（US-19。W14 の Bolt 90）の画面の層のステップ。予約は、同じシナリオで営業担当者が確定したもの。開発用のデータには荷受人企業の
 * 利用者がいないので、画面では「利用者が未登録」の拒否（AC6）と、開示項目・有効期間の表示を確かめる。招待を発行する主成功は、業務ルール層の
 * 受入シナリオと画面の単体テストで確かめる（テスト戦略）。
 */
public class InviteConsigneeUiSteps {

    private static final String INVITE_LINK = "荷受人を招待する";
    private static final String DETAIL_URL_SUFFIX = "**/customer/bookings/";

    private final BrowserSession browser;
    private final UiScenarioState state;
    private final UiUsers users;
    private final BookingPartyQuery bookings;

    public InviteConsigneeUiSteps(
            BrowserSession browser, UiScenarioState state, UiUsers users, BookingPartyQuery bookings) {
        this.browser = browser;
        this.state = state;
        this.users = users;
        this.bookings = bookings;
    }

    private Page page() {
        return browser.page();
    }

    private Locator link(String name) {
        return page().getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(name));
    }

    @もし("キー操作だけで予約一覧の先頭の予約の詳細から荷受人の招待の画面を開く")
    public void キー操作だけで招待の画面を開く() {
        page().locator("body").focus();
        browser.tabUntilFocused(link(state.trackingNumber() + " の予約の詳細"));
        page().keyboard().press("Enter");
        page().waitForURL(DETAIL_URL_SUFFIX + state.trackingNumber());
        browser.checkAccessibility();
        page().locator("body").focus();
        browser.tabUntilFocused(link(INVITE_LINK));
        page().keyboard().press("Enter");
        page().waitForURL("**/consignee-invitations/new");
        browser.checkAccessibility();
    }

    @ならば("荷受人の招待の画面に荷受人の企業と開示項目と有効期間が示される")
    public void 招待の画面に示される() {
        assertThat(page().locator("#invitation-notice")).containsText("招待を受諾するまで、荷受人は予約を参照できません。");
        assertThat(page().locator("#consignee-company")).not().isEmpty();
        assertThat(page().locator("main")).containsText("到着予定");
        assertThat(page().locator("main")).containsText("現在状態");
        assertThat(page().locator("main")).containsText("主要実績");
        assertThat(page().locator("main")).containsText("最終更新時刻");
        assertThat(page().locator("main")).containsText("招待の日から 14 日間");
    }

    @もし("キー操作だけで荷受人を招待する")
    public void キー操作だけで荷受人を招待する() {
        browser.tabUntilFocused(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(INVITE_LINK)));
        page().keyboard().press("Enter");
        // 送信の前後で URL が同じなので、URL では待てない。送信前の画面にない結果の通知が出るのを待ってから検査する。
        assertThat(page().getByRole(AriaRole.ALERT)).isVisible();
        browser.checkAccessibility();
    }

    @前提("予約の荷受人に招待が発行されている")
    public void 招待が発行されている() {
        BookingParties parties =
                bookings.findByTrackingNumber(state.trackingNumber()).orElseThrow();
        users.inviteBookingConsignee(parties.bookingId(), parties.consigneeCompanyId());
    }

    @ならば("荷受人の招待の画面にすでにある招待と取消しの操作が示される")
    public void すでにある招待と取消しの操作() {
        assertThat(page().locator("#existing-status")).containsText("招待中");
        assertThat(page().locator("#revocation-notice")).containsText("取り消すと、荷受人はこの予約を参照できなくなります");
        assertThat(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("招待を取り消す")))
                .isVisible();
    }

    @もし("キー操作だけで確認のチェックを入れて招待を取り消す")
    public void 確認のうえ取り消す() {
        browser.tabUntilFocused(
                page().getByRole(AriaRole.CHECKBOX, new Page.GetByRoleOptions().setName("荷受人の参照を取り消すことを確認しました")));
        page().keyboard().press("Space");
        browser.tabUntilFocused(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("招待を取り消す")));
        page().keyboard().press("Enter");
        page().waitForURL(DETAIL_URL_SUFFIX + state.trackingNumber());
        assertThat(page().getByRole(AriaRole.STATUS).first()).isVisible();
        browser.checkAccessibility();
    }

    @ならば("予約の詳細に取消しの結果が示され招待の画面は再び招待できる状態になる")
    public void 取消しの結果() {
        assertThat(page().getByRole(AriaRole.STATUS).first()).containsText("荷受人の招待を取り消しました");
        page().locator("body").focus();
        browser.tabUntilFocused(link(INVITE_LINK));
        page().keyboard().press("Enter");
        page().waitForURL("**/consignee-invitations/new");
        assertThat(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(INVITE_LINK)))
                .isVisible();
        assertThat(page().locator("#existing-status")).hasCount(0);
        browser.checkAccessibility();
    }

    @ならば("荷受人の企業に登録済みの利用者がいないため招待は発行されず、システム管理者への依頼が示される")
    public void 利用者がいないため発行されない() {
        assertThat(page().getByRole(AriaRole.ALERT)).containsText("荷受人の企業に登録済みの利用者がいないため、招待を発行できません。");
        assertThat(page().getByRole(AriaRole.ALERT)).containsText("システム管理者に、荷受人の企業の利用者の登録を依頼してください。");
    }
}
