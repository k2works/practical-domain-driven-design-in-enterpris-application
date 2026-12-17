package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.interfaces.api.BookingPartyQuery;
import com.example.cargotracker.shared.domain.Role;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * 荷受人の追跡の照会（C-11。US-10。W14 の Bolt 93）の画面の層のステップ。予約は、同じシナリオで営業担当者が確定したもの。参照の許可と取消しは、
 * テストの準備として行を直接書く（荷主の画面の操作は荷主の画面のシナリオと業務ルール層で確かめる）。荷受人のブラウザはログインしたまま、取消しの
 * 次の照会で拒否されることを確かめる（IA-INV-06）。拒否の記録は、実際の監査記録の表で数える。
 */
public class ConsigneeTrackingUiSteps {

    private final BrowserSession browser;
    private final UiScenarioState state;
    private final UiUsers users;
    private final BookingPartyQuery bookings;
    private final String baseUrl;

    public ConsigneeTrackingUiSteps(
            BrowserSession browser,
            UiScenarioState state,
            UiUsers users,
            BookingPartyQuery bookings,
            @LocalServerPort int port,
            @Value("${ui.base-url:}") String configuredBaseUrl) {
        this.browser = browser;
        this.state = state;
        this.users = users;
        this.bookings = bookings;
        this.baseUrl = configuredBaseUrl.isBlank() ? "http://localhost:" + port : configuredBaseUrl;
    }

    private Page page() {
        return browser.page();
    }

    @前提("荷受人の企業の利用者がいる")
    public void 荷受人の利用者がいる() {
        users.of(Role.CONSIGNEE);
    }

    @前提("予約の追跡の参照が荷受人に許可されている")
    public void 参照が許可されている() {
        users.of(Role.CONSIGNEE);
        users.acceptedBookingGrant(bookings.findByTrackingNumber(state.trackingNumber())
                .orElseThrow()
                .bookingId());
    }

    @もし("荷受人が追跡の照会を開く")
    public void 追跡の照会を開く() {
        browser.navigate(baseUrl + "/consignee/tracking");
        assertThat(page().getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setLevel(1)))
                .containsText("Track a shipment");
        browser.checkAccessibility();
    }

    @もし("キー操作だけで予約の追跡番号を入れて照会する")
    public void 追跡番号を入れて照会する() {
        page().locator("body").focus();
        browser.tabUntilFocused(page().getByLabel("追跡番号 / Tracking number"));
        page().keyboard().press("Control+A");
        page().keyboard().type(state.trackingNumber());
        page().keyboard().press("Enter");
        // 同じ URL の再読み込みになるので、結果の領域（結果または拒否の文）が出るのを待つ
        assertThat(page().locator("#tracking-number, #tracking-unavailable").first())
                .isVisible();
        browser.checkAccessibility();
    }

    @もし("荷主担当者が予約の追跡の参照の許可を取り消す")
    public void 許可を取り消す() {
        users.revokeConsigneeInvitations();
    }

    @ならば("照会の結果に追跡番号と開示される 4 項目だけが日本語と英語で示される")
    public void 結果が示される() {
        assertThat(page().locator("#tracking-number")).hasText(state.trackingNumber());
        assertThat(page().locator("#tracking")).containsText("到着予定");
        assertThat(page().locator("#tracking")).containsText("Estimated arrival");
        assertThat(page().locator("#tracking")).containsText("現在状態");
        assertThat(page().locator("#tracking")).containsText("Current status");
        assertThat(page().locator("#tracking")).containsText("最終更新時刻");
        assertThat(page().locator("#tracking")).containsText("Last update");
        assertThat(page().getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("主要実績 / Key milestones")))
                .isVisible();
        // 一覧は追跡番号・到着予定・現在状態・最終更新時刻の 4 つ（主要実績は見出しと一覧）。料金・契約条件・書類・ほかの予約を示さない（BR-07）
        assertThat(page().locator("#tracking dt")).hasCount(4);
        assertThat(page().locator("main")).not().containsText("料金");
    }

    @ならば("照会できない旨が理由なしで示され追跡は示されない")
    public void 照会できない旨が示される() {
        assertThat(page().locator("#tracking-unavailable")).containsText("この追跡番号は照会できません");
        assertThat(page().locator("#tracking-unavailable")).containsText("This tracking number cannot be viewed");
        assertThat(page().locator("#tracking-number")).hasCount(0);
        assertThat(page().locator("#tracking")).hasCount(0);
    }

    @ならば("取消し後の試行が範囲外の試行として記録されている")
    public void 取消し後の試行が記録されている() {
        assertThat(users.scopeDenialCount(
                        "ACCESS_GRANT", users.latestGrantOfConsigneeCompany().toString()))
                .isEqualTo(1);
    }

    @ならば("許可のない予約への試行が範囲外の試行として記録されている")
    public void 許可のない予約への試行が記録されている() {
        assertThat(users.scopeDenialCount("BOOKING", state.trackingNumber())).isEqualTo(1);
    }
}
