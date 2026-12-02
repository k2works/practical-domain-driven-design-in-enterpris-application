package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import java.util.regex.Pattern;

/**
 * データ責任者の S-18 復旧照合（US-15 AC3。Bolt 78）。停止の記録・手動情報・復旧の記録は {@link RecordOutageUiSteps} の操作を使う。
 * 操作はキーだけで行う（Tab で欄へ、Enter で送信）。
 */
public class ReconcileRecoveryUiSteps {

    private final BrowserSession browser;

    public ReconcileRecoveryUiSteps(BrowserSession browser) {
        this.browser = browser;
    }

    @ならば("停止の詳細に復旧照合を始める欄が示され、復旧照合はまだ始めていない")
    public void 始める欄が示される() {
        assertThat(page().getByRole(
                                AriaRole.HEADING,
                                new Page.GetByRoleOptions().setName("復旧照合").setExact(true)))
                .isVisible();
        assertThat(page().getByText("この停止の復旧照合は、まだ始めていません。")).isVisible();
        assertThat(page().getByLabel("期待する件数", new Page.GetByLabelOptions().setExact(true)))
                .isVisible();
        browser.checkAccessibility();
    }

    @もし("キー操作だけで期待する件数を空にして復旧照合を始める")
    public void 空で始める() {
        enter("", "復旧照合を始める");
    }

    @もし("キー操作だけで期待する件数 {string} で復旧照合を始める")
    public void 始める(String expected) {
        enter(expected, "復旧照合を始める");
    }

    @もし("キー操作だけで期待する件数 {string} で復旧照合を作り直す")
    public void 作り直す(String expected) {
        enter(expected, "復旧照合を作り直す");
    }

    @ならば("復旧照合は照合中で、受信件数 {int} 件と期待する件数 {int} 件が一致しないことが示される")
    public void 一致しない(int received, int expected) {
        assertThat(page().getByText("状態: 照合中")).isVisible();
        Locator warning = page().getByRole(AriaRole.ALERT).filter(new Locator.FilterOptions().setHasText("件数が一致しません"));
        assertThat(warning).isVisible();
        assertThat(warning).containsText("受信件数 " + received + " 件");
        assertThat(warning).containsText("期待する件数は " + expected + " 件");
        browser.checkAccessibility();
    }

    @ならば("復旧照合は照合中で、受信件数と期待する件数が一致していることが示される")
    public void 一致している() {
        assertThat(page().getByText("状態: 照合中")).isVisible();
        assertThat(page().getByText(Pattern.compile("受信件数と期待する件数は一致しています"))).isVisible();
        assertThat(page().getByText("件数が一致しません")).hasCount(0);
        browser.checkAccessibility();
    }

    @ならば("復旧照合の差異に {string} と {string} が示される")
    public void 差異が示される(String kind, String key) {
        Locator row = page().getByRole(AriaRole.ROW)
                .filter(new Locator.FilterOptions().setHasText(key))
                .filter(new Locator.FilterOptions().setHasText(kind));
        assertThat(row).hasCount(1);
        assertThat(row.getByRole(
                        AriaRole.CELL,
                        new Locator.GetByRoleOptions().setName(kind).setExact(true)))
                .isVisible();
    }

    private void enter(String expected, String button) {
        Locator field = page().getByLabel("期待する件数", new Page.GetByLabelOptions().setExact(true));
        browser.tabUntilFocused(field);
        page().keyboard().press("ControlOrMeta+a");
        page().keyboard().press("Delete");
        if (!expected.isEmpty()) {
            page().keyboard().type(expected);
        }
        browser.tabUntilFocused(page().getByRole(
                        AriaRole.BUTTON,
                        new Page.GetByRoleOptions().setName(button).setExact(true)));
        page().waitForResponse(
                        response -> "POST".equals(response.request().method()),
                        () -> page().keyboard().press("Enter"));
        page().waitForLoadState();
    }

    private Page page() {
        return browser.page();
    }
}
