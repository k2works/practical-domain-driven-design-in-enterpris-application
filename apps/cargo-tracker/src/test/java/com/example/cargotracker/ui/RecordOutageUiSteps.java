package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * データ責任者の S-18 連携停止と手動情報（US-15 AC1。Bolt 77）。情報源は提供元の名前にシナリオの UUID を含めて表に入れ、選択肢を名前で選ぶ（共有の
 * PostgreSQL のほかの情報源に左右されない。T-230）。操作はキーだけで行う（Tab で欄へ、Enter で送信）。ホームを開くところは
 * {@link ExternalDataIngestionUiSteps} の「データ責任者がホームを開く」を使う。
 */
public class RecordOutageUiSteps {

    private static final String LIST_URL = "/staff/external-data/outages";

    private final BrowserSession browser;
    private final JdbcTemplate jdbc;
    private String provider = "停止 UI 運送-" + UUID.randomUUID();

    public RecordOutageUiSteps(BrowserSession browser, JdbcTemplate jdbc) {
        this.browser = browser;
        this.jdbc = jdbc;
    }

    /** 情報源の選定・承認は運用の手順で画面がないので、テストの準備として表に入れる。 */
    @前提("停止を記録できる承認済みの主要実績の情報源がある")
    public void 承認済みの主要実績の情報源がある() {
        jdbc.update(
                "INSERT INTO external_data.data_source (id, provider, record_type, approval_status, version)"
                        + " VALUES (?, ?, 'MILESTONE', 'APPROVED', 0)",
                UUID.randomUUID(),
                provider);
    }

    /**
     * マニュアルのキャプチャ（{@code @manual}）に写る提供元の名前を指定する。DB を前の実行から引き継いだときは、情報源を入れ直さず承認済みに戻して使う
     * （提供元と原本種別の一意制約 {@code uk_data_source} に違反しない）。
     */
    @前提("停止を記録できる承認済みの主要実績の情報源 {string} がある")
    public void 名前を指定した承認済みの主要実績の情報源がある(String providerName) {
        provider = providerName;
        int updated = jdbc.update(
                "UPDATE external_data.data_source SET approval_status = 'APPROVED'"
                        + " WHERE provider = ? AND record_type = 'MILESTONE'",
                provider);
        if (updated == 0) {
            承認済みの主要実績の情報源がある();
        }
    }

    @もし("キー操作だけでナビの連携停止を開く")
    public void ナビの連携停止を開く() {
        page().locator("body").focus();
        browser.tabUntilFocused(page().getByRole(
                        AriaRole.LINK,
                        new Page.GetByRoleOptions().setName("連携停止").setExact(true)));
        page().keyboard().press("Enter");
        page().waitForURL("**" + LIST_URL);
    }

    @ならば("連携停止の一覧が開き、この情報源の停止はまだない")
    public void 一覧が開く() {
        assertThat(page().getByRole(
                                AriaRole.HEADING,
                                new Page.GetByRoleOptions().setName("連携停止").setExact(true)))
                .isVisible();
        assertThat(page().getByLabel(label())).isVisible();
        assertThat(page().getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(provider + " の停止の詳細")))
                .hasCount(0);
        browser.checkAccessibility();
    }

    @もし("キー操作だけで情報源を選び開始の時刻 {string} で停止の開始を記録する")
    public void 開始を記録する(String startedAt) {
        page().locator("body").focus();
        browser.tabUntilGroup("情報源");
        Locator target = page().getByLabel(label());
        Locator group = page().getByRole(
                        AriaRole.GROUP,
                        new Page.GetByRoleOptions().setName("情報源").setExact(true))
                .getByRole(AriaRole.RADIO);
        int options = group.count();
        for (int i = 0;
                i < options && !(Boolean) target.evaluate("element => element === document.activeElement");
                i++) {
            page().keyboard().press("ArrowDown");
        }
        page().keyboard().press("Space");
        assertThat(target).isChecked();
        typeInto(page().getByLabel("開始の時刻（日本時間）", new Page.GetByLabelOptions().setExact(true)), startedAt);
        submit("停止の開始を記録する");
    }

    @ならば("停止の詳細に知らせ {string} と停止が続いていることが示される")
    public void 開始の知らせ(String notice) {
        assertThat(page().getByRole(AriaRole.STATUS).filter(new Locator.FilterOptions().setHasText(notice)))
                .isVisible();
        assertThat(page().getByText("復旧: 続いている")).isVisible();
        browser.checkAccessibility();
    }

    @もし("キー操作だけで出典を空にして手動情報を登録する")
    public void 出典を空にして登録する() {
        fillEntry("V2026-001", "JPTYO を 12/01 に出港", "");
    }

    @もし("キー操作だけで航海番号 {string}・内容 {string}・出典 {string} の手動情報を登録する")
    public void 手動情報を登録する(String voyageNumber, String value, String sourceRef) {
        fillEntry(voyageNumber, value, sourceRef);
    }

    @ならば("停止の詳細のエラー要約に {string} が示される")
    public void エラー要約が示される(String message) {
        Locator summary = page().locator("#error-summary");
        assertThat(summary).isVisible();
        assertThat(summary).isFocused();
        assertThat(summary).containsText(message);
        browser.checkAccessibility();
    }

    @ならば("停止の詳細に知らせ {string} が示される")
    public void 登録の知らせ(String notice) {
        assertThat(page().getByRole(AriaRole.STATUS).filter(new Locator.FilterOptions().setHasText(notice)))
                .isVisible();
        browser.checkAccessibility();
    }

    @ならば("手動情報の一覧に {string} と {string} と状態 {string} が示される")
    public void 手動情報の一覧(String key, String sourceRef, String state) {
        Locator row = page().getByRole(AriaRole.ROW).filter(new Locator.FilterOptions().setHasText(key));
        assertThat(row).containsText(sourceRef);
        assertThat(row.getByRole(
                        AriaRole.CELL,
                        new Locator.GetByRoleOptions().setName(state).setExact(true)))
                .isVisible();
    }

    @もし("キー操作だけで復旧の時刻 {string} で復旧を記録する")
    public void 復旧を記録する(String endedAt) {
        typeInto(page().getByLabel("復旧の時刻（日本時間）", new Page.GetByLabelOptions().setExact(true)), endedAt);
        submit("復旧を記録する");
    }

    @ならば("停止の詳細に知らせ {string} と停止が終わっていて登録の欄がないことが示される")
    public void 復旧の知らせ(String notice) {
        assertThat(page().getByRole(AriaRole.STATUS).filter(new Locator.FilterOptions().setHasText(notice)))
                .isVisible();
        assertThat(page().getByText(Pattern.compile("この停止は終わっています"))).isVisible();
        assertThat(page().getByLabel("内容", new Page.GetByLabelOptions().setExact(true)))
                .hasCount(0);
        assertThat(page().getByLabel("復旧の時刻（日本時間）", new Page.GetByLabelOptions().setExact(true)))
                .hasCount(0);
        browser.checkAccessibility();
    }

    private void fillEntry(String voyageNumber, String value, String sourceRef) {
        page().locator("body").focus();
        browser.tabUntilFocused(page().getByLabel("航海", new Page.GetByLabelOptions().setExact(true)));
        page().keyboard().press("Space");
        typeInto(page().getByLabel("対象のキー", new Page.GetByLabelOptions().setExact(true)), voyageNumber);
        typeInto(page().getByLabel("内容", new Page.GetByLabelOptions().setExact(true)), value);
        typeInto(page().getByLabel("出典", new Page.GetByLabelOptions().setExact(true)), sourceRef);
        submit("手動情報を登録する");
    }

    private String label() {
        return provider + "（主要実績）";
    }

    private void typeInto(Locator field, String text) {
        browser.tabUntilFocused(field);
        page().keyboard().press("ControlOrMeta+a");
        page().keyboard().press("Delete");
        if (!text.isEmpty()) {
            page().keyboard().type(text);
        }
    }

    /** 送信のボタンまで Tab で進み、Enter を押して、送信の応答（POST）と読み込みを待つ。 */
    private void submit(String name) {
        browser.tabUntilFocused(page().getByRole(
                        AriaRole.BUTTON,
                        new Page.GetByRoleOptions().setName(name).setExact(true)));
        page().waitForResponse(
                        response -> "POST".equals(response.request().method()),
                        () -> page().keyboard().press("Enter"));
        page().waitForLoadState();
    }

    private Page page() {
        return browser.page();
    }
}
