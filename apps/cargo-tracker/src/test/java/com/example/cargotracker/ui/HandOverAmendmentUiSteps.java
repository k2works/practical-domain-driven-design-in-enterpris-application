package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;

/** 集荷の後の変更・取消しの依頼と有人対応への引き継ぎ（US-05 AC6。Bolt 66）の画面の層のステップ。 */
public class HandOverAmendmentUiSteps {

    private static final String REQUEST_LINK = "変更・取消しを依頼する";
    private static final String DETAIL_URL_SUFFIX = "**/customer/bookings/";
    private static final int MAX_RELOADS = 40;
    private static final int RELOAD_INTERVAL_MILLIS = 250;

    private final BrowserSession browser;
    private final UiScenarioState state;
    private String caseNumber;

    public HandOverAmendmentUiSteps(BrowserSession browser, UiScenarioState state) {
        this.browser = browser;
        this.state = state;
    }

    private Page page() {
        return browser.page();
    }

    private Locator link(String name) {
        return page().getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(name));
    }

    private Locator button(String name) {
        return page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name));
    }

    /** 集荷の通知はコミットの後に非同期で届くので、状態が変わるまで読み直す。 */
    @かつ("荷主の予約の詳細を更新して状態が {string} になるのを待つ")
    public void 状態になるのを待つ(String status) {
        Locator current = page().locator("dt:text-is('状態') + dd");
        for (int i = 0; i < MAX_RELOADS && !status.equals(current.innerText()); i++) {
            page().waitForTimeout(RELOAD_INTERVAL_MILLIS);
            page().reload();
        }
        assertThat(current).hasText(status);
        browser.checkAccessibility();
    }

    @もし("キー操作だけで依頼の画面を開き、取消しを選んで内容と理由 {string} を入れて引き継ぎを依頼する")
    public void キー操作だけで依頼する(String detail) {
        page().locator("body").focus();
        browser.tabUntilFocused(link(REQUEST_LINK));
        page().keyboard().press("Enter");
        page().waitForURL("**/amendment-requests/new");
        browser.checkAccessibility();
        assertThat(page().locator("#amendment-notice")).containsText("担当者の対応に引き継ぎます。");
        page().locator("body").focus();
        // 何も選んでいないラジオボタンの組は最初の項目に焦点が当たり、下の矢印で次を選ぶ
        browser.tabUntilFocused(page().getByLabel("変更", new Page.GetByLabelOptions().setExact(true)));
        page().keyboard().press("ArrowDown");
        assertThat(page().getByLabel("取消し", new Page.GetByLabelOptions().setExact(true)))
                .isChecked();
        browser.tabUntilFocused(page().getByLabel("内容と理由（必須。4,000 文字まで）"));
        page().keyboard().type(detail);
        browser.tabUntilFocused(button("引き継ぎを依頼する"));
        page().keyboard().press("Enter");
        page().waitForURL(DETAIL_URL_SUFFIX + state.trackingNumber());
        browser.checkAccessibility();
    }

    @ならば("荷主の予約の詳細に受付番号が示され、依頼は有人対応へ引き継ぎと示される")
    public void 受付番号が示される() {
        caseNumber = page().locator("dt:text-is('受付番号') + dd").innerText();
        assertThat(caseNumber).matches("SC-\\d{4}-\\d{4,}");
        assertThat(page().getByRole(AriaRole.STATUS)).containsText("受付番号 " + caseNumber);
        assertThat(page().locator("dt:text-is('状況') + dd")).hasText("有人対応へ引き継ぎ");
        assertThat(page().locator("dt:text-is('判断の理由') + dd")).hasCount(0);
    }

    @もし("キー操作だけで受付番号から問い合わせの詳細を開く")
    public void 問い合わせの詳細を開く() {
        page().locator("body").focus();
        browser.tabUntilFocused(link(caseNumber));
        page().keyboard().press("Enter");
        page().waitForURL("**/customer/inquiries/" + caseNumber);
    }

    @ならば("受付番号の問い合わせの詳細が開く")
    public void 問い合わせの詳細が開く() {
        assertThat(page().getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("問い合わせ " + caseNumber)))
                .isVisible();
        browser.checkAccessibility();
    }

    @もし("キー操作だけで引き継いだ申請の受付番号から有人案件の詳細を開く")
    public void 有人案件の詳細を開く() {
        browser.checkAccessibility();
        page().locator("body").focus();
        browser.tabUntilFocused(link(caseNumber));
        page().keyboard().press("Enter");
        page().waitForURL("**/staff/service-cases/" + caseNumber);
    }

    @ならば("有人案件の詳細は優先度の高い変更・取消しの案件で内容に {string} を含む")
    public void 有人案件の詳細の内容(String detail) {
        assertThat(page().locator("dt:text-is('種類') + dd")).hasText("変更・取消し");
        assertThat(page().locator("dt:text-is('優先度') + dd")).hasText("高");
        assertThat(page().locator("dt:text-is('担当部門') + dd")).hasText("営業部");
        assertThat(page().locator("dt:text-is('内容') + dd")).containsText(detail);
        browser.checkAccessibility();
    }

    @もし("荷主の予約の詳細から依頼の画面を開く")
    public void 依頼の画面を開く() {
        link(REQUEST_LINK).click();
        page().waitForURL("**/amendment-requests/new");
        browser.checkAccessibility();
    }

    @もし("取消しの依頼を内容と理由 {string} で送る")
    public void 依頼を送る(String detail) {
        page().getByLabel("取消し", new Page.GetByLabelOptions().setExact(true)).check();
        page().getByLabel("内容と理由（必須。4,000 文字まで）").fill(detail);
        button("引き継ぎを依頼する").click();
        page().waitForURL(DETAIL_URL_SUFFIX + state.trackingNumber());
        browser.checkAccessibility();
    }
}
