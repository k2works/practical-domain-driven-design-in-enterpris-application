package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

/** 取消しの申請の営業の判断（US-05 AC5。Bolt 65）の画面の層のステップ。 */
public class DecideAmendmentUiSteps {

    private static final String DECISION_LINK = "申請 1 を判断する";

    private final BrowserSession browser;
    private final UiScenarioState state;
    private final JdbcTemplate jdbc;
    private final String baseUrl;

    public DecideAmendmentUiSteps(
            BrowserSession browser,
            UiScenarioState state,
            JdbcTemplate jdbc,
            @LocalServerPort int port,
            @Value("${ui.base-url:}") String configuredBaseUrl) {
        this.browser = browser;
        this.state = state;
        this.jdbc = jdbc;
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

    @ならば("荷主の予約一覧の先頭の予約の追跡の状況は {string} である")
    public void 荷主の予約一覧の追跡の状況(String tracking) {
        assertThat(page().locator("tbody tr").first().locator("td").nth(3)).hasText(tracking);
        browser.checkAccessibility();
    }

    @もし("荷主担当者が追跡の照会の一覧を開く")
    public void 追跡の照会の一覧を開く() {
        page().navigate(baseUrl + "/customer/tracking-records");
    }

    @ならば("荷主の追跡の照会の一覧と結果は現在の状態が {string} である")
    public void 荷主の追跡の照会(String status) {
        Locator row = page().locator("tbody tr").first();
        assertThat(row.locator("td").nth(1)).hasText(status);
        browser.checkAccessibility();
        row.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(state.trackingNumber()))
                .click();
        page().waitForURL("**/customer/tracking-records/" + state.trackingNumber());
        assertThat(page().locator("dt:text-is('現在の状態') + dd")).hasText(status);
        browser.checkAccessibility();
    }

    @ならば("荷主の予約の詳細は取消済みで、承認と理由 {string} が示され、申請の入口はない")
    public void 荷主の詳細は取消済み(String note) {
        assertThat(page().locator("dt:text-is('状態') + dd")).hasText("取消済み");
        assertThat(page().locator("dt:text-is('状況') + dd")).hasText("承認");
        assertThat(page().locator("dt:text-is('判断の理由') + dd")).hasText(note);
        assertThat(page().locator("main")).containsText("この予約は取り消されました。");
        assertThat(link("変更・取消しを申請する")).hasCount(0);
    }

    @もし("変更の申請を内容と理由 {string} で送る")
    public void 変更の申請を送る(String detail) {
        page().getByLabel("変更", new Page.GetByLabelOptions().setExact(true)).check();
        page().getByLabel("内容と理由（必須。4,000 文字まで）").fill(detail);
        page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("申請する"))
                .click();
        page().waitForURL("**/customer/bookings/" + state.trackingNumber());
    }

    @もし("キー操作だけで申請 {int} の判断を開き、承認と料金の影響を選んで理由 {string} を入れて記録する")
    public void キー操作だけで変更を承認する(int requestNo, String note) {
        page().locator("body").focus();
        browser.tabUntilFocused(link("申請 " + requestNo + " を判断する"));
        page().keyboard().press("Enter");
        page().waitForURL("**/amendment-requests/" + requestNo + "/decision");
        browser.checkAccessibility();
        assertThat(page().locator("#decision-notice")).containsText("確定済みに戻せます");
        page().locator("body").focus();
        browser.tabUntilFocused(page().getByLabel("承認する", new Page.GetByLabelOptions().setExact(true)));
        page().keyboard().press("Space");
        browser.tabUntilFocused(page().getByLabel("判断の理由（必須。4,000 文字まで。荷主にも示します）"));
        page().keyboard().type(note);
        browser.tabUntilFocused(page().getByLabel("料金に影響する（再見積りと荷主の再承認が必要）"));
        page().keyboard().press("Space");
        browser.tabUntilFocused(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("判断を記録する")));
        page().keyboard().press("Enter");
        page().waitForURL("**/staff/bookings/" + state.trackingNumber());
        browser.checkAccessibility();
    }

    /** 経路に影響する変更の承認（D-200。Bolt 122）。料金の影響の選び方は {@link #キー操作だけで変更を承認する} と同じで、経路の影響を選ぶ。 */
    @もし("キー操作だけで申請 {int} の判断を開き、承認と経路の影響を選んで理由 {string} を入れて記録する")
    public void キー操作だけで経路に影響する変更を承認する(int requestNo, String note) {
        page().locator("body").focus();
        browser.tabUntilFocused(link("申請 " + requestNo + " を判断する"));
        page().keyboard().press("Enter");
        page().waitForURL("**/amendment-requests/" + requestNo + "/decision");
        browser.checkAccessibility();
        page().locator("body").focus();
        browser.tabUntilFocused(page().getByLabel("承認する", new Page.GetByLabelOptions().setExact(true)));
        page().keyboard().press("Space");
        browser.tabUntilFocused(page().getByLabel("判断の理由（必須。4,000 文字まで。荷主にも示します）"));
        page().keyboard().type(note);
        browser.tabUntilFocused(page().getByLabel("経路に影響する（経路の再設計が必要）"));
        page().keyboard().press("Space");
        browser.tabUntilFocused(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("判断を記録する")));
        page().keyboard().press("Enter");
        page().waitForURL("**/staff/bookings/" + state.trackingNumber());
        browser.checkAccessibility();
    }

    /** DE-37 の受け取りは非同期なので、候補の比較が再設計要になって荷主の申請が出るまで開き直す。 */
    @ならば("経路設計者は再設計の画面で、荷主の申請 {int} の内容 {string} を読める")
    public void 再設計の画面で荷主の申請を読める(int requestNo, String detail) {
        String caseNumber = jdbc.queryForObject(
                "SELECT case_number FROM routing.routing_case WHERE transport_request_number = ?",
                String.class,
                state.transportRequestNumber());
        String heading = "荷主の申請（申請 " + requestNo + "）";
        BrowserSession.awaitEventually("案件が再設計要にならない（DE-37 の受け取りを待ちきれない）", 500, () -> {
            browser.navigate(baseUrl + "/staff/routing-cases/" + caseNumber);
            return page().locator("main").innerText().contains(heading);
        });
        assertThat(page().locator("main")).containsText(detail);
        browser.checkAccessibility();
        page().getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("再設計を始める"))
                .click();
        page().waitForURL("**/staff/routing-cases/" + caseNumber + "/redesign");
        assertThat(page().locator("main")).containsText(heading);
        assertThat(page().locator("main")).containsText(detail);
        browser.checkAccessibility();
    }

    @ならば("社内の予約の詳細は変更中で、現在の合意の版 1 と変更中の版 2 と必要な対応 {string} が示される")
    public void 社内の詳細は変更中(String need) {
        assertThat(page().getByRole(AriaRole.STATUS)).containsText("申請 1 を承認し、予約を変更中にしました");
        assertThat(page().locator("dt:text-is('状態') + dd")).hasText("変更中");
        assertThat(heading("予約版 1（現在の合意）")).isVisible();
        assertThat(heading("予約版 2（変更中）")).isVisible();
        assertThat(page().locator("dt:text-is('必要な対応') + dd li")).hasText(need);
    }

    @ならば("荷主の予約の詳細は変更中で、必要な対応 {string} と担当営業の連絡を待つ案内が示される")
    public void 荷主の詳細は変更中(String need) {
        assertThat(page().locator("dt:text-is('状態') + dd")).hasText("変更中");
        assertThat(heading("予約版 2（変更中）")).isVisible();
        assertThat(page().locator("dt:text-is('必要な対応') + dd li")).hasText(need);
        assertThat(page().locator("main")).containsText("この予約は変更中です。担当営業からの連絡をお待ちください。");
        assertThat(link("変更・取消しを申請する")).hasCount(0);
    }

    /** 変更の結果の表示（D-201。Bolt 120）。確定・取りやめの後に、状況へ結果を添え、済んだ必要な対応を示さない。 */
    @もし("キー操作だけで予約の詳細から変更を取りやめる")
    public void 変更を取りやめる() {
        browser.tabUntilFocused(page().getByLabel("取りやめると取り消せないことを確かめました"));
        page().keyboard().press("Space");
        browser.tabUntilFocused(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("変更を取りやめる")));
        page().keyboard().press("Enter");
        page().waitForURL("**/staff/bookings/" + state.trackingNumber());
    }

    @ならば("社内の予約の詳細は確定済みに戻り、申請 1 の状況は {string} で始まり必要な対応は示されない")
    public void 社内の詳細は取りやめの結果を示す(String status) {
        assertThat(page().locator("dt:text-is('状態') + dd")).hasText("確定済み");
        assertThat(page().locator("dt:text-is('状況') + dd")).hasText(PlaywrightText.startingWith(status));
        assertThat(page().locator("dt:text-is('必要な対応') + dd")).hasCount(0);
        browser.checkAccessibility();
    }

    @ならば("荷主の予約の詳細は確定済みに戻り、申請 1 の状況は {string} で始まり必要な対応は示されない")
    public void 荷主の詳細は取りやめの結果を示す(String status) {
        assertThat(page().locator("dt:text-is('状態') + dd")).hasText("確定済み");
        assertThat(page().locator("dt:text-is('状況') + dd")).hasText(PlaywrightText.startingWith(status));
        assertThat(page().locator("dt:text-is('必要な対応') + dd")).hasCount(0);
        browser.checkAccessibility();
    }

    private Locator heading(String name) {
        return page().getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(name));
    }

    @もし("申請 {int} の判断の画面の URL を開く")
    public void 判断の画面を開く(int requestNo) {
        browser.navigate(baseUrl + "/staff/bookings/" + state.trackingNumber() + "/amendment-requests/" + requestNo
                + "/decision");
        browser.checkAccessibility();
    }
}
