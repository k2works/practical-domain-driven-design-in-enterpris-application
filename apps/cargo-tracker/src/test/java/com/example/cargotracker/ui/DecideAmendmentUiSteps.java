package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;

/** 取消しの申請の営業の判断（US-05 AC5。Bolt 65）の画面の層のステップ。 */
public class DecideAmendmentUiSteps {

    private static final String DECISION_LINK = "申請 1 を判断する";

    private final BrowserSession browser;
    private final UiScenarioState state;
    private final String baseUrl;

    public DecideAmendmentUiSteps(
            BrowserSession browser,
            UiScenarioState state,
            @LocalServerPort int port,
            @Value("${ui.base-url:}") String configuredBaseUrl) {
        this.browser = browser;
        this.state = state;
        this.baseUrl = configuredBaseUrl.isBlank() ? "http://localhost:" + port : configuredBaseUrl;
    }

    private Page page() {
        return browser.page();
    }

    private Locator link(String name) {
        return page().getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(name));
    }

    @もし("キー操作だけで申請 {int} の判断を開き、承認を選んで理由 {string} を入れ、取り消せないことを確かめて記録する")
    public void キー操作だけで承認する(int requestNo, String note) {
        page().locator("body").focus();
        browser.tabUntilFocused(link("申請 " + requestNo + " を判断する"));
        page().keyboard().press("Enter");
        page().waitForURL("**/amendment-requests/" + requestNo + "/decision");
        browser.checkAccessibility();
        assertThat(page().locator("#decision-notice")).containsText("元に戻せません。");
        page().locator("body").focus();
        browser.tabUntilFocused(page().getByLabel("承認する", new Page.GetByLabelOptions().setExact(true)));
        page().keyboard().press("Space");
        browser.tabUntilFocused(page().getByLabel("判断の理由（必須。4,000 文字まで。荷主にも示します）"));
        page().keyboard().type(note);
        browser.tabUntilFocused(page().getByLabel("承認すると取り消せないことを確かめました（承認するとき）"));
        page().keyboard().press("Space");
        browser.tabUntilFocused(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("判断を記録する")));
        page().keyboard().press("Enter");
        page().waitForURL("**/staff/bookings/" + state.trackingNumber());
        browser.checkAccessibility();
    }

    @ならば("社内の予約の詳細は取消済みで、申請は承認と理由 {string} が示され、判断の入口はない")
    public void 社内の詳細は取消済み(String note) {
        assertThat(page().getByRole(AriaRole.STATUS)).containsText("申請 1 を承認し、予約を取り消しました");
        assertThat(page().locator("dt:text-is('状態') + dd")).hasText("取消済み");
        assertThat(page().locator("dt:text-is('状況') + dd")).hasText("承認");
        assertThat(page().locator("dt:text-is('判断の理由') + dd")).hasText(note);
        assertThat(link(DECISION_LINK)).hasCount(0);
    }

    @ならば("荷主の予約の詳細は取消済みで、承認と理由 {string} が示され、申請の入口はない")
    public void 荷主の詳細は取消済み(String note) {
        assertThat(page().locator("dt:text-is('状態') + dd")).hasText("取消済み");
        assertThat(page().locator("dt:text-is('状況') + dd")).hasText("承認");
        assertThat(page().locator("dt:text-is('判断の理由') + dd")).hasText(note);
        assertThat(page().locator("main")).containsText("この予約は取り消されました。");
        assertThat(link("変更・取消しを申請する")).hasCount(0);
    }

    @もし("申請 {int} の判断の画面の URL を開く")
    public void 判断の画面を開く(int requestNo) {
        browser.navigate(baseUrl + "/staff/bookings/" + state.trackingNumber() + "/amendment-requests/" + requestNo
                + "/decision");
        browser.checkAccessibility();
    }
}
