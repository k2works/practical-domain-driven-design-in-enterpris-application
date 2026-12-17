package com.example.cargotracker.booking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequestOutcome;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * 本予約の後の変更・取消しの申請（US-05 AC3、B-INV-06・13。Bolt 64）のステップ定義。予約の入力ポートだけを呼ぶ。申請する荷主担当者は、
 * 「予約が確定している」の予約（{@link BookingFixture#terms()}）の荷主企業に属する。
 */
public class AmendmentRequestSteps {

    private static final AuthenticatedActor SHIPPER =
            actor("00000000-0000-0000-0000-000000000301", BookingFixture.terms().shipperCompanyId(), Role.SHIPPER);
    private static final AuthenticatedActor OTHER_SHIPPER = actor(
            "00000000-0000-0000-0000-000000000302",
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-00000000f099")),
            Role.SHIPPER);
    private static final AuthenticatedActor SUPPORT = actor(
            "00000000-0000-0000-0000-000000000202", BookingFixture.terms().shipperCompanyId(), Role.CUSTOMER_SUPPORT);

    private final AmendmentCommandService commandService;
    private final InMemoryBookingRepository bookings;
    private AmendmentRequestOutcome lastOutcome;
    private String lastTrackingNumber;
    private Long openedVersion;

    public AmendmentRequestSteps(AmendmentCommandService commandService, InMemoryBookingRepository bookings) {
        this.commandService = commandService;
        this.bookings = bookings;
    }

    @もし("^荷主担当者が追跡番号 \"([^\"]*)\" の予約の(変更|取消し)を内容と理由 \"([^\"]*)\" で申請する$")
    public void 荷主担当者が申請する(String trackingNumber, String kind, String detail) {
        request(trackingNumber, kind, detail, SHIPPER);
    }

    @もし("他社の荷主担当者が追跡番号 {string} の予約の取消しを申請する")
    public void 他社の荷主担当者が申請する(String trackingNumber) {
        request(trackingNumber, "取消し", "出荷を取りやめた", OTHER_SHIPPER);
    }

    @もし("カスタマーサポートが追跡番号 {string} の予約の取消しを申請する")
    public void カスタマーサポートが申請する(String trackingNumber) {
        request(trackingNumber, "取消し", "出荷を取りやめた", SUPPORT);
    }

    /** 申請の画面を開いたときの予約の版を控える（Bolt 67）。 */
    @前提("荷主担当者が追跡番号 {string} の予約の申請の画面を開いている")
    public void 申請の画面を開いている(String trackingNumber) {
        openedVersion = booking(trackingNumber).aggregateVersion();
    }

    @もし("^開いたままの画面から追跡番号 \"([^\"]*)\" の予約の(変更|取消し)を内容と理由 \"([^\"]*)\" で申請する$")
    public void 開いたままの画面から申請する(String trackingNumber, String kind, String detail) {
        lastTrackingNumber = trackingNumber;
        lastOutcome = commandService.request(
                new RequestAmendmentCommand(trackingNumber, openedVersion, kind(kind), detail, SHIPPER));
    }

    @ならば("申請の結果は {string} である")
    public void 申請の結果(String result) {
        switch (result) {
            case "営業の承認待ち" -> assertThat(lastOutcome).isEqualTo(new AmendmentRequestOutcome.Requested(1));
            case "承認待ちの申請がある" -> rejected(AmendmentRejection.ALREADY_PENDING);
            case "有人対応へ引き継いだ" -> assertThat(lastOutcome).isInstanceOf(AmendmentRequestOutcome.HandedOver.class);
            case "変更中は申請できない" -> rejected(AmendmentRejection.UNDER_AMENDMENT);
            case "内容と理由が必要" -> rejected(AmendmentRejection.DETAIL_REQUIRED);
            case "予約が更新されている" -> rejected(AmendmentRejection.STALE_VERSION);
            case "担当範囲の外" -> assertThat(lastOutcome).isEqualTo(new AmendmentRequestOutcome.OutOfScope());
            case "申請する権限がない" -> assertThat(lastOutcome).isEqualTo(new AmendmentRequestOutcome.Forbidden());
            default -> throw new IllegalArgumentException("未知の結果: " + result);
        }
    }

    @ならば("申請 {int} は {string}・{string} で、内容と理由 {string} と申請者と申請日時 {string} が記録されている")
    public void 申請が記録されている(int requestNo, String kind, String status, String detail, String requestedAt) {
        assertThat(status).isEqualTo("承認待ち");
        assertThat(booking(lastTrackingNumber).amendmentRequests())
                .containsExactly(new AmendmentRequest(
                        requestNo,
                        kind(kind),
                        AmendmentStatus.PENDING,
                        detail,
                        SHIPPER.userId().value(),
                        new UtcInstant(Instant.parse(requestedAt))));
    }

    @ならば("追跡番号 {string} の予約の申請は {int} 件である")
    public void 申請の件数(String trackingNumber, int count) {
        assertThat(booking(trackingNumber).amendmentRequests()).hasSize(count);
    }

    private void request(String trackingNumber, String kind, String detail, AuthenticatedActor actor) {
        lastTrackingNumber = trackingNumber;
        lastOutcome = commandService.request(new RequestAmendmentCommand(
                trackingNumber, booking(trackingNumber).aggregateVersion(), kind(kind), detail, actor));
    }

    private void rejected(AmendmentRejection rejection) {
        assertThat(lastOutcome).isEqualTo(new AmendmentRequestOutcome.Rejected(rejection));
    }

    private Booking booking(String trackingNumber) {
        return bookings.findByTrackingNumber(new TrackingNumber(trackingNumber)).orElseThrow();
    }

    private static AmendmentKind kind(String name) {
        return switch (name) {
            case "変更" -> AmendmentKind.CHANGE;
            case "取消し" -> AmendmentKind.CANCELLATION;
            default -> throw new IllegalArgumentException("知らない申請の種類: " + name);
        };
    }

    private static AuthenticatedActor actor(String userId, CompanyId companyId, Role role) {
        return new AuthenticatedActor(
                new UserId(UUID.fromString(userId)), companyId, Set.of(role), "担当者", "会社", Set.of());
    }
}
