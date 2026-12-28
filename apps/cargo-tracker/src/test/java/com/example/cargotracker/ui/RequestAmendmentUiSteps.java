package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;

/**
 * 本予約の後の変更・取消しの申請（US-05 AC3。Bolt 64）の画面の層のステップ。予約は、同じシナリオで営業担当者が確定したもの。
 */
public class RequestAmendmentUiSteps {

    private static final String REQUEST_LINK = "変更・取消しを申請する";
    private static final String DETAIL_URL_SUFFIX = "**/customer/bookings/";

    private final BrowserSession browser;
    private final UiScenarioState state;

    public RequestAmendmentUiSteps(BrowserSession browser, UiScenarioState state) {
        this.browser = browser;
        this.state = state;
    }

    private Page page() {
        return browser.page();
    }

    private Locator link(String name) {
        return page().getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(name));
    }

    private Locator detailLink() {
        return link(state.trackingNumber() + " の予約の詳細");
    }

    private Locator firstStaffRow() {
        return page().locator("tbody tr").first();
    }

    @もし("キー操作だけで予約一覧の先頭の予約の詳細から申請の画面を開き、取消しを選んで内容と理由 {string} を入れて申請する")
    public void キー操作だけで取消しを申請する(String detail) {
        page().locator("body").focus();
        browser.tabUntilFocused(detailLink());
        page().keyboard().press("Enter");
        page().waitForURL(DETAIL_URL_SUFFIX + state.trackingNumber());
        browser.checkAccessibility();
        page().locator("body").focus();
        browser.tabUntilFocused(link(REQUEST_LINK));
        page().keyboard().press("Enter");
        page().waitForURL("**/amendment-requests/new");
        browser.checkAccessibility();
        assertThat(page().locator("#amendment-notice")).containsText("申請しても予約は変わりません。");
        page().locator("body").focus();
        // 何も選んでいないラジオボタンの組は最初の項目に焦点が当たり、下の矢印で次を選ぶ
        browser.tabUntilFocused(page().getByLabel("変更", new Page.GetByLabelOptions().setExact(true)));
        page().keyboard().press("ArrowDown");
        assertThat(page().getByLabel("取消し", new Page.GetByLabelOptions().setExact(true)))
                .isChecked();
        browser.tabUntilFocused(page().getByLabel("内容と理由（必須。4,000 文字まで）"));
        page().keyboard().type(detail);
        browser.tabUntilFocused(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("申請する")));
        page().keyboard().press("Enter");
        page().waitForURL(DETAIL_URL_SUFFIX + state.trackingNumber());
        browser.checkAccessibility();
    }

    @ならば("荷主の予約の詳細は状態が {string} のままで、取消しの申請が営業の承認待ちと示され、申請の入口はない")
    public void 荷主の予約の詳細に承認待ちと示される(String status) {
        assertThat(page().getByRole(AriaRole.STATUS)).containsText("変更・取消しの申請を受け付けました（申請 1）。");
        assertThat(page().locator("dt:text-is('状態') + dd")).hasText(status);
        assertThat(page().locator("dt:text-is('種類') + dd")).hasText("取消し");
        assertThat(page().locator("dt:text-is('状況') + dd")).hasText("営業の承認待ち");
        assertThat(page().locator("main")).containsText("承認待ちの申請があります。営業担当者の判断をお待ちください。");
        assertThat(link(REQUEST_LINK)).hasCount(0);
    }

    @ならば("社内の予約一覧の先頭の予約の変更・取消しの申請は {string} である")
    public void 社内の予約一覧に示される(String amendment) {
        assertThat(firstStaffRow().locator("td").nth(5)).hasText(amendment);
        browser.checkAccessibility();
    }

    /** 営業が変更中の予約に気づく手段（D-202。Bolt 119）。予約の状態の列は追跡の開始の次。 */
    @ならば("社内の予約一覧の先頭の予約の予約の状態は {string} である")
    public void 社内の予約一覧の予約の状態が示される(String status) {
        assertThat(firstStaffRow().locator("td").nth(4)).hasText(status);
        browser.checkAccessibility();
    }

    @もし("キー操作だけで申請のある予約の社内の詳細を開く")
    public void 社内の詳細を開く() {
        page().locator("body").focus();
        browser.tabUntilFocused(firstStaffRow()
                .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(state.trackingNumber())));
        page().keyboard().press("Enter");
        page().waitForURL("**/staff/bookings/" + state.trackingNumber());
    }

    @ならば("社内の予約の詳細に取消しの申請が承認待ちで内容と理由 {string} とともに示される")
    public void 社内の予約の詳細に示される(String detail) {
        assertThat(page().locator("dt:text-is('種類') + dd")).hasText("取消し");
        assertThat(page().locator("dt:text-is('状況') + dd")).hasText("承認待ち");
        assertThat(page().locator("dt:text-is('内容と理由') + dd")).hasText(detail);
        browser.checkAccessibility();
    }

    @もし("取消しの申請を内容と理由 {string} で送る")
    public void 取消しの申請を送る(String detail) {
        page().getByLabel("取消し", new Page.GetByLabelOptions().setExact(true)).check();
        page().getByLabel("内容と理由（必須。4,000 文字まで）").fill(detail);
        page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("申請する"))
                .click();
        page().waitForURL(DETAIL_URL_SUFFIX + state.trackingNumber());
    }

    @もし("荷主の予約一覧の先頭の予約の詳細を開く")
    public void 予約の詳細を開く() {
        detailLink().click();
        page().waitForURL(DETAIL_URL_SUFFIX + state.trackingNumber());
        browser.checkAccessibility();
    }

    @もし("荷主の予約の詳細から申請の画面を開く")
    public void 申請の画面を開く() {
        link(REQUEST_LINK).click();
        page().waitForURL("**/amendment-requests/new");
        browser.checkAccessibility();
    }
}
