package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * 本予約の前の取下げ（US-05 AC2。Bolt 63）の画面の層のステップ。
 */
public class WithdrawTransportRequestUiSteps {

    private static final String WITHDRAW_LINK = "この見積依頼を取り下げる";
    private static final String SUBMIT = "理由を付けて取り下げる";

    private final BrowserSession browser;
    private final UiScenarioState state;
    private final String baseUrl;

    public WithdrawTransportRequestUiSteps(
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

    private String number() {
        return state.transportRequestNumber();
    }

    private Locator link(String name) {
        return page().getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(name));
    }

    private Locator button(String name) {
        return page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name));
    }

    @もし("取下げの確認の画面を開き、キー操作だけで理由 {string} を入れ、取り消せないことを確かめて取り下げる")
    public void キー操作だけで取り下げる(String reason) {
        page().locator("body").focus();
        browser.tabUntilFocused(link(WITHDRAW_LINK));
        page().keyboard().press("Enter");
        page().waitForURL("**/customer/transport-requests/" + number() + "/withdrawal");
        browser.checkAccessibility();
        assertThat(page().locator("#withdrawal-notice")).containsText("取り下げると元に戻せません。");
        page().locator("body").focus();
        browser.tabUntilFocused(page().getByLabel("取下げの理由（必須。4,000 文字まで）"));
        page().keyboard().type(reason);
        browser.tabUntilFocused(page().getByLabel("取り下げると取り消せないことを確かめました"));
        page().keyboard().press("Space");
        browser.tabUntilFocused(button(SUBMIT));
        page().keyboard().press("Enter");
        page().waitForURL(SubmitTransportRequestUiSteps.DETAIL_URL);
        browser.checkAccessibility();
    }

    @もし("取下げの確認の画面の URL を開く")
    public void 取下げの画面を開く() {
        browser.navigate(baseUrl + "/customer/transport-requests/" + number() + "/withdrawal");
        browser.checkAccessibility();
    }

    @ならば("見積依頼の詳細に取下げ済みと理由 {string} が表示され、変更と取下げと回答の入口はない")
    public void 取下げ済みが表示される(String reason) {
        assertThat(page().getByRole(AriaRole.STATUS)).containsText(number() + " を取り下げました");
        assertThat(page().locator("dt:text-is('状態') + dd")).hasText("取下げ済み");
        assertThat(page().locator("dt:text-is('取下げの理由') + dd")).hasText(reason);
        assertThat(page().locator("main")).containsText("見積依頼を取り下げたため、この見積りは使えません（読み取り専用）。");
        assertThat(link("条件を変更する")).hasCount(0);
        assertThat(link(WITHDRAW_LINK)).hasCount(0);
        assertThat(link("見積りに回答する")).hasCount(0);
    }

    @ならば("社内の見積り 1 は取下げで無効と示され、提示と再見積りの操作はない")
    public void 社内の見積りは取下げで無効と示される() {
        assertThat(page().locator("main")).containsText("荷主が見積依頼を取り下げたため、この見積りは無効です（読み取り専用）。");
        assertThat(link("再見積りする")).hasCount(0);
        assertThat(button("社内承認して提示する")).hasCount(0);
    }
}
