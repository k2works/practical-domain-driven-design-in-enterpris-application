package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.example.cargotracker.shared.domain.Role;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;

/** 監査証跡の照会（S-21。US-17。Bolt 68）の画面の層のステップ。 */
public class AuditTrailUiSteps {

    private static final String PATH = "/staff/audit-records";

    private final BrowserSession browser;
    private final Clock clock;
    private final String baseUrl;

    public AuditTrailUiSteps(
            BrowserSession browser,
            Clock clock,
            @LocalServerPort int port,
            @Value("${ui.base-url:}") String configuredBaseUrl) {
        this.browser = browser;
        this.clock = clock;
        this.baseUrl = configuredBaseUrl.isBlank() ? "http://localhost:" + port : configuredBaseUrl;
    }

    private Page page() {
        return browser.page();
    }

    private String today() {
        return LocalDate.ofInstant(clock.instant(), ZoneId.of("Asia/Tokyo")).toString();
    }

    @前提("営業担当者が監査証跡の照会の URL を開くと権限がないと示される")
    public void 営業担当者は開けない() {
        browser.signInAs(Role.SALES, baseUrl + "/login");
        page().navigate(baseUrl + PATH);
        assertThat(page().getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setLevel(1)))
                .containsText("権限");
        assertThat(page().locator("table")).hasCount(0);
        browser.checkAccessibility();
    }

    @もし("監査担当者がナビから監査証跡の照会を開く")
    public void ナビから開く() {
        browser.navigate(baseUrl + "/staff/kpi-observations");
        page().getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("監査証跡"))
                .click();
        page().waitForURL("**" + PATH);
    }

    @ならば("監査証跡の画面は欠落の点検の対象を示す")
    public void 欠落の点検の対象を示す() {
        // 画面の層は実際の時計で動くので、点検の開始時刻の前後と欠落の件数には依らない文だけを確かめる
        assertThat(page().locator("section[aria-labelledby=audit-gaps-heading]"))
                .containsText("以後の見積依頼・見積り・経路設計案件・予約・追跡記録の操作を点検しています。");
        browser.checkAccessibility();
    }

    @ならば("監査証跡の画面は記録している範囲を示し、表をまだ示さない")
    public void 範囲を示す() {
        assertThat(page().locator("#audit-scope"))
                .containsText(
                        "業務の操作は、見積依頼の承認・差戻し・条件の変更・取下げ、見積りの提示・承認・辞退、経路の確定、本予約の確定と予約の変更・取消しの申請・判断・確定・取りやめ、追跡の実績の登録・採用、訂正の登録・承認・却下、荷受人の招待・受諾・取消しを記録しています。有人案件の対応などはまだ記録していません。記録がないことは、操作がなかったことを意味しません。");
        assertThat(page().locator("table")).hasCount(0);
        browser.checkAccessibility();
    }

    @もし("キー操作だけで今日の期間と対象の種類 {string} を指定して照会する")
    public void キー操作で照会する(String targetType) {
        // 日付の欄のキー入力の並びはブラウザの言語で変わるので、日付と選択の値は直接入れ、送るのはキー操作にする
        page().getByLabel("開始日（必須）").fill(today());
        page().getByLabel("終了日（必須。開始日を含めて 31 日まで。対象の種類と ID を指定したときは 366 日まで）").fill(today());
        // 「対象の ID（対象の種類を選んだとき）」の欄にも部分一致するので、完全一致で引く
        page().getByLabel("対象の種類", new Page.GetByLabelOptions().setExact(true))
                .selectOption(new com.microsoft.playwright.options.SelectOption().setLabel(targetType));
        page().locator("body").focus();
        browser.tabUntilFocused(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("照会する")));
        page().keyboard().press("Enter");
        page().waitForURL("**" + PATH + "?**");
    }

    @もし("監査担当者が今日の監査証跡を照会する")
    public void 今日の監査証跡を照会する() {
        browser.navigate(baseUrl + PATH + "?from=" + today() + "&to=" + today());
        browser.checkAccessibility();
    }

    @もし("監査担当者が今日の監査証跡の対象の種類 {string} の 2 ページ目を開く")
    public void 二ページ目を開く(String targetType) {
        // 対象の種類の値は画面の選択肢から引く
        String value = page().getByLabel("対象の種類", new Page.GetByLabelOptions().setExact(true))
                .locator("option")
                .filter(new Locator.FilterOptions().setHasText(targetType))
                .getAttribute("value");
        browser.navigate(baseUrl + PATH + "?from=" + today() + "&to=" + today() + "&targetType=" + value + "&page=2");
    }

    @ならば("このページに記録はないと示され、前の 200 件で 1 ページ目に戻れる")
    public void 前のページに戻れる() {
        assertThat(page().getByRole(AriaRole.STATUS)).containsText("このページに記録はありません。");
        browser.checkAccessibility();
        page().getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("前の 200 件"))
                .click();
        page().waitForURL("**page=1");
        assertThat(page().locator("tbody tr").first()).isVisible();
    }

    @ならば("監査証跡の {string} の変更の後は {string} である")
    public void 変更の後(String action, String state) {
        Locator row = page().locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(action))
                .last();
        assertThat(row.locator("td").nth(6)).containsText("後: " + state);
    }

    @ならば("監査証跡に {string} が {string} の結果 {string} で示される")
    public void 操作が示される(String action, String version, String result) {
        // ほかのシナリオの記録も今日の表に並ぶので、最後の行（このシナリオの操作）を見る
        Locator row = page().locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(action))
                .last();
        assertThat(row.locator("td").nth(3)).containsText("（" + version + "）");
        assertThat(row.locator("td").nth(4)).hasText(result);
        browser.checkAccessibility();
    }

    @ならば("監査証跡に営業担当者の {string} が結果 {string} で示される")
    public void 試行が示される(String action, String result) {
        Locator row = page().locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(action))
                .last();
        assertThat(row.locator("td").nth(2)).containsText("営業");
        assertThat(row.locator("td").nth(4)).hasText(result);
        browser.checkAccessibility();
    }
}
