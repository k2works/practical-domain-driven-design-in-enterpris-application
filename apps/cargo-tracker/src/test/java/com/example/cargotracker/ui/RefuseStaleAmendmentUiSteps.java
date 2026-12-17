package com.example.cargotracker.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.example.cargotracker.booking.application.internal.commandservices.TransportPhaseCommandService;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import java.util.UUID;

/** 古い版からの申請の拒否（US-05 AC7。Bolt 67）の画面の層のステップ。 */
public class RefuseStaleAmendmentUiSteps {

    private static final String DETAIL_LABEL = "内容と理由（必須。4,000 文字まで）";

    private final BrowserSession browser;
    private final UiScenarioState state;
    private final BookingRepository bookings;
    private final TransportPhaseCommandService transportPhases;

    public RefuseStaleAmendmentUiSteps(
            BrowserSession browser,
            UiScenarioState state,
            BookingRepository bookings,
            TransportPhaseCommandService transportPhases) {
        this.browser = browser;
        this.state = state;
        this.bookings = bookings;
        this.transportPhases = transportPhases;
    }

    private Page page() {
        return browser.page();
    }

    /** 開いた画面はそのままにして、別の操作（集荷の通知）で予約の版を進める。 */
    @前提("申請の画面を開いている間に予約に集荷が記録される")
    public void 集荷が記録される() {
        Booking booking = bookings.findByTrackingNumber(new TrackingNumber(state.trackingNumber()))
                .orElseThrow();
        transportPhases.recordPickup(booking.id(), UUID.randomUUID(), state.trackingNumber(), 1);
    }

    @もし("キー操作だけで開いたままの画面から取消しを内容と理由 {string} で送る")
    public void 開いたままの画面から送る(String detail) {
        page().locator("body").focus();
        // 何も選んでいないラジオボタンの組は最初の項目に焦点が当たり、下の矢印で次を選ぶ
        browser.tabUntilFocused(page().getByLabel("変更", new Page.GetByLabelOptions().setExact(true)));
        page().keyboard().press("ArrowDown");
        browser.tabUntilFocused(page().getByLabel(DETAIL_LABEL));
        page().keyboard().type(detail);
        browser.tabUntilFocused(page().getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("申請する")));
        page().keyboard().press("Enter");
        assertThat(page().getByRole(AriaRole.ALERT)).isVisible();
    }

    @ならば("申請の画面に予約が更新されたことと引き継ぎの案内が示され、入力 {string} が残る")
    public void 更新されたことと案内が示される(String detail) {
        assertThat(page().getByRole(AriaRole.ALERT)).hasText("この予約はほかの操作で更新されています。最新の内容を確かめてから、もう一度送ってください。");
        assertThat(page().locator("#amendment-notice")).containsText("担当者の対応に引き継ぎます。");
        assertThat(page().getByLabel("取消し", new Page.GetByLabelOptions().setExact(true)))
                .isChecked();
        assertThat(page().getByLabel(DETAIL_LABEL)).hasValue(detail);
        browser.checkAccessibility();
    }
}
