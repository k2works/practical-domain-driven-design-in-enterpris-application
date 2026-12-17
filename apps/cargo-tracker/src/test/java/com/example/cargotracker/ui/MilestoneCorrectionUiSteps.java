package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;

/** 主要実績の訂正の画面の層のステップ定義（S-12 から S-13 の訂正の入力・確認・登録。US-13。Bolt 73）。 */
public class MilestoneCorrectionUiSteps {

    private final BrowserSession browser;
    private final UiScenarioState state;
    private final UiUsers users;
    private final String baseUrl;

    public MilestoneCorrectionUiSteps(
            BrowserSession browser,
            UiScenarioState state,
            UiUsers users,
            @org.springframework.boot.test.web.server.LocalServerPort int port,
            @org.springframework.beans.factory.annotation.Value("${ui.base-url:}") String configuredBaseUrl) {
        this.browser = browser;
        this.state = state;
        this.users = users;
        this.baseUrl = configuredBaseUrl.isBlank() ? "http://localhost:" + port : configuredBaseUrl;
    }

    @もし("キー操作だけで追跡の詳細の実績 {int} の訂正を開く")
    public void 実績の訂正を開く(int milestoneNo) {
        page().locator("body").focus();
        browser.tabUntilFocused(correctionLink(milestoneNo));
        page().keyboard().press("Enter");
        page().waitForURL("**" + corrections(milestoneNo) + "/new");
        assertThat(heading("実績 " + milestoneNo + " の訂正 " + state.trackingNumber()))
                .isVisible();
        browser.checkAccessibility();
    }

    @ならば("訂正の画面の場所は {string}、発生時刻は {string} が入っている")
    public void 訂正の画面の初期値(String location, String occurredAt) {
        assertThat(location()).hasValue(location);
        assertThat(page().getByLabel("発生時刻（日本時間）")).hasValue(occurredAt);
        assertThat(reason()).hasValue("");
    }

    @もし("キー操作だけで訂正の場所を {string}、理由を {string} にして確認へ進む")
    public void 場所と理由を入れて確認へ進む(String location, String reason) {
        page().locator("body").focus();
        typeInto(location(), location);
        typeInto(reason(), reason);
        確認へ進む();
    }

    @もし("キー操作だけで訂正の確認へ進む")
    public void 確認へ進む() {
        submit("確認へ進む");
    }

    @ならば("訂正の画面のエラー要約に {string} が示される")
    public void エラー要約が示される(String message) {
        assertThat(page().locator("#error-summary")).containsText(message);
        assertThat(page().locator("#error-summary")).isFocused();
    }

    @ならば("訂正の確認の画面に場所の今の値 {string} と訂正の値 {string} と理由 {string} が示される")
    public void 確認の画面が示される(String current, String corrected, String reasonText) {
        assertThat(page().getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("訂正の確認")))
                .isVisible();
        Locator row = page().getByRole(AriaRole.TABLE, new Page.GetByRoleOptions().setName("今の値と訂正の値"))
                .locator("tbody tr")
                .nth(1);
        assertThat(row.locator("td").nth(0)).hasText(current);
        assertThat(row.locator("td").nth(1)).hasText(corrected);
        assertThat(page().locator("main")).containsText(reasonText);
        assertThat(page().locator("main")).containsText("まだ登録していません。");
        browser.checkAccessibility();
    }

    @もし("キー操作だけで訂正の入力に戻る")
    public void 入力に戻る() {
        submit("入力に戻る");
    }

    @ならば("訂正の画面の場所は {string}、理由は {string} が残っている")
    public void 入力が残っている(String location, String reasonText) {
        assertThat(location()).hasValue(location);
        assertThat(reason()).hasValue(reasonText);
        browser.checkAccessibility();
    }

    @もし("キー操作だけで訂正を登録する")
    public void 訂正を登録する() {
        page().locator("body").focus();
        browser.tabUntilFocused(button("訂正を登録する"));
        page().keyboard().press("Enter");
        page().waitForURL("**/staff/tracking-records/" + state.trackingNumber());
        page().waitForLoadState();
        browser.checkAccessibility();
    }

    @ならば("追跡の詳細に実績 {int} を訂正するリンクがない")
    public void 訂正のリンクがない(int milestoneNo) {
        assertThat(correctionLink(milestoneNo)).hasCount(0);
    }

    @もし("キー操作だけで訂正の発生時刻を {string}、理由を {string} にして確認へ進む")
    public void 発生時刻と理由を入れて確認へ進む(String occurredAt, String reasonText) {
        page().locator("body").focus();
        typeInto(page().getByLabel("発生時刻（日本時間）"), occurredAt);
        typeInto(reason(), reasonText);
        確認へ進む();
    }

    @ならば("訂正の画面に現在状態 {string} と影響 {string} と実行者が示される")
    public void 現在状態と影響と実行者が示される(String status, String impact) {
        assertThat(page().locator("dt:text-is('現在状態') + dd")).hasText(status);
        assertThat(page().locator("#correction-impact")).containsText(impact);
        assertThat(page().locator("dt:text-is('実行者') + dd")).containsText("追跡");
        browser.checkAccessibility();
    }

    @ならば("追跡一覧の確定した予約の行に訂正の承認待ちの印が示される")
    public void 一覧に承認待ちの印が示される() {
        page().navigate(baseUrl + "/staff/tracking-records");
        Locator row = page().locator("tbody tr")
                .filter(new Locator.FilterOptions()
                        .setHas(page().getByRole(
                                        AriaRole.LINK, new Page.GetByRoleOptions().setName(state.trackingNumber()))));
        assertThat(row).containsText("訂正の承認待ち");
        browser.checkAccessibility();
    }

    @もし("キー操作だけで訂正 {int} の確認を開く")
    public void 訂正の確認を開く(int correctionNo) {
        page().locator("body").focus();
        browser.tabUntilFocused(page().getByRole(
                        AriaRole.LINK,
                        new Page.GetByRoleOptions()
                                .setName("訂正 " + correctionNo + " を確認する")
                                .setExact(true)));
        page().keyboard().press("Enter");
        page().waitForURL("**/staff/tracking-records/" + state.trackingNumber() + "/corrections/" + correctionNo);
        browser.checkAccessibility();
    }

    @ならば("訂正の承認の画面に別の追跡管理者の確認が必要なことが示され承認のボタンがない")
    public void 本人には承認のボタンがない() {
        assertThat(page().locator("main")).containsText("別の追跡管理者の確認が必要です。");
        assertThat(button("訂正を承認する")).hasCount(0);
        browser.checkAccessibility();
    }

    @もし("別の追跡管理者がログインして確定した予約の追跡の詳細を開く")
    public void 別の追跡管理者が開く() {
        browser.signInAsUser(
                users.secondTrackingManager(),
                com.example.cargotracker.shared.domain.Role.TRACKING_MANAGER,
                baseUrl + "/login");
        page().navigate(baseUrl + "/staff/tracking-records/" + state.trackingNumber());
        browser.checkAccessibility();
    }

    @もし("キー操作だけで訂正を承認する")
    public void 訂正を承認する() {
        page().locator("body").focus();
        browser.tabUntilFocused(button("訂正を承認する"));
        page().keyboard().press("Enter");
        page().waitForURL("**/staff/tracking-records/" + state.trackingNumber());
        page().waitForLoadState();
        browser.checkAccessibility();
    }

    @ならば("訂正の承認の画面に却下が取り下げになることが示される")
    public void 取り下げの案内が示される() {
        assertThat(page().locator("main")).containsText("却下すると、取り下げになります。");
    }

    /** 誤りがあれば同じ画面、なければ追跡の詳細に戻る。どちらも読み込み終わってから検査する。 */
    @もし("キー操作だけで却下の理由を {string} にして訂正を却下する")
    public void 理由を入れて却下する(String reasonText) {
        page().locator("body").focus();
        typeInto(page().getByLabel("却下の理由", new Page.GetByLabelOptions().setExact(true)), reasonText);
        submit("訂正を却下する");
    }

    @もし("キー操作だけで追跡の詳細の実績 {int} の下書きの修正を開く")
    public void 下書きの修正を開く(int milestoneNo) {
        page().locator("body").focus();
        browser.tabUntilFocused(page().getByRole(
                        AriaRole.LINK,
                        new Page.GetByRoleOptions()
                                .setName("実績 " + milestoneNo + " の下書きを直す")
                                .setExact(true)));
        page().keyboard().press("Enter");
        page().waitForURL("**/milestones/" + milestoneNo + "/revision");
        assertThat(heading("実績 " + milestoneNo + " の下書きを直す " + state.trackingNumber()))
                .isVisible();
        browser.checkAccessibility();
    }

    @もし("キー操作だけで下書きの場所を {string} にして直す")
    public void 下書きの場所を直す(String location) {
        page().locator("body").focus();
        typeInto(location(), location);
        submit("下書きを直す");
    }

    @ならば("下書きの修正の画面のエラー要約に {string} が示される")
    public void 下書きの修正のエラー要約(String message) {
        assertThat(page().locator("#error-summary")).containsText(message);
    }

    @ならば("追跡の詳細に実績 {int} を訂正するリンクがある")
    public void 訂正のリンクがある(int milestoneNo) {
        assertThat(correctionLink(milestoneNo)).isVisible();
    }

    /**
     * 送った後の画面が読み込み終わってから検査する。誤りがあれば送り先がそのまま画面を返し、受け付ければ転送先を開くので、どちらも状態 200 の
     * 画面の応答を待つ（転送の応答で検査を始めると、画面が移る途中になる）。どの画面かは次のステップが確かめる。
     */
    private void submit(String label) {
        browser.tabUntilFocused(button(label));
        page().waitForResponse(
                        response -> response.request().isNavigationRequest() && response.status() == 200,
                        () -> page().keyboard().press("Enter"));
        page().waitForLoadState();
        browser.checkAccessibility();
    }

    private String corrections(int milestoneNo) {
        return "/staff/tracking-records/" + state.trackingNumber() + "/milestones/" + milestoneNo + "/corrections";
    }

    private Locator correctionLink(int milestoneNo) {
        return page().getByRole(
                        AriaRole.LINK,
                        new Page.GetByRoleOptions()
                                .setName("実績 " + milestoneNo + " を訂正する")
                                .setExact(true));
    }

    private Locator heading(String name) {
        return page().getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(name));
    }

    private Locator button(String label) {
        return page().getByRole(
                        AriaRole.BUTTON,
                        new Page.GetByRoleOptions().setName(label).setExact(true));
    }

    private Locator location() {
        return page().getByLabel("場所", new Page.GetByLabelOptions().setExact(true));
    }

    private Locator reason() {
        return page().getByLabel("訂正の理由", new Page.GetByLabelOptions().setExact(true));
    }

    private void typeInto(Locator field, String text) {
        browser.tabUntilFocused(field);
        page().keyboard().press("ControlOrMeta+a");
        page().keyboard().press("Delete");
        if (!text.isEmpty()) {
            page().keyboard().type(text);
        }
    }

    private Page page() {
        return browser.page();
    }
}
