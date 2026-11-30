package com.example.cargotracker.booking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentDecisionOutcome;
import com.example.cargotracker.booking.application.sagas.BookingSaga;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.entities.BookingVersion;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecision;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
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
 * 取消しの申請の営業の承認と却下（US-05 AC5、B-INV-06・10。Bolt 65）のステップ定義。予約の入力ポートだけを呼ぶ。追跡の実績の確かめは、
 * 本番と同じ追跡の公開 API の実装を通す（ADR-024）。
 */
public class AmendmentDecisionSteps {

    private static final CompanyId SHIPPER_COMPANY = BookingFixture.terms().shipperCompanyId();
    private static final AuthenticatedActor SALES =
            actor("00000000-0000-0000-0000-000000000201", Role.SALES, Set.of(SHIPPER_COMPANY));
    private static final AuthenticatedActor UNASSIGNED_SALES =
            actor("00000000-0000-0000-0000-000000000204", Role.SALES, Set.of());
    private static final AuthenticatedActor SUPPORT =
            actor("00000000-0000-0000-0000-000000000202", Role.CUSTOMER_SUPPORT, Set.of(SHIPPER_COMPANY));

    private final AmendmentCommandService commandService;
    private final InMemoryBookingRepository bookings;
    private final InMemoryBookingSagaRepository sagas;
    private AmendmentDecisionOutcome lastOutcome;
    private String lastTrackingNumber = BookingFixture.TRACKING_NUMBER.value();

    public AmendmentDecisionSteps(
            AmendmentCommandService commandService,
            InMemoryBookingRepository bookings,
            InMemoryBookingSagaRepository sagas) {
        this.commandService = commandService;
        this.bookings = bookings;
        this.sagas = sagas;
    }

    @もし("^営業担当者が追跡番号 \"([^\"]*)\" の申請 (\\d+) を理由 \"([^\"]*)\" で(承認|却下)する$")
    public void 営業担当者が判断する(String trackingNumber, int requestNo, String note, String decision) {
        decide(trackingNumber, requestNo, "承認".equals(decision), note, SALES);
    }

    @もし("担当の外の営業担当者が追跡番号 {string} の申請 {int} の承認を試みる")
    public void 担当の外の営業担当者が承認する(String trackingNumber, int requestNo) {
        decide(trackingNumber, requestNo, true, "取消し", UNASSIGNED_SALES);
    }

    @もし("判断するカスタマーサポートが追跡番号 {string} の申請 {int} の承認を試みる")
    public void カスタマーサポートが承認する(String trackingNumber, int requestNo) {
        decide(trackingNumber, requestNo, true, "取消し", SUPPORT);
    }

    @もし("^営業担当者が追跡番号 \"([^\"]*)\" の申請 (\\d+) を料金の影響 \"(あり|なし)\"・経路の影響 \"(あり|なし)\"・理由 \"([^\"]*)\" で承認する$")
    public void 影響を示して承認する(String trackingNumber, int requestNo, String price, String route, String note) {
        lastTrackingNumber = trackingNumber;
        lastOutcome = commandService.decide(new DecideAmendmentCommand(
                trackingNumber,
                requestNo,
                booking(trackingNumber).aggregateVersion(),
                true,
                "あり".equals(price),
                "あり".equals(route),
                note,
                SALES));
    }

    @ならば("予約版 1 は確定したまま残り、予約版 2 は版 1 の内容の写しで確定していない")
    public void 予約版が増える() {
        Booking booking = booking(lastTrackingNumber);
        assertThat(booking.versions()).hasSize(2);
        BookingVersion agreed = booking.versions().getFirst();
        BookingVersion amending = booking.currentVersion();
        assertThat(agreed.agreed()).isTrue();
        assertThat(booking.agreedVersion()).isEqualTo(agreed);
        assertThat(amending.versionNo()).isEqualTo(2);
        assertThat(amending.terms()).isEqualTo(agreed.terms());
        assertThat(amending.agreed()).isFalse();
        assertThat(amending.confirmedBy()).isNull();
        assertThat(amending.committedAt()).isNull();
    }

    @ならば("予約版は {int} つだけである")
    public void 予約版の数(int count) {
        assertThat(booking(lastTrackingNumber).versions()).hasSize(count);
    }

    @ならば("申請 {int} の影響は料金 {string}・経路 {string} である")
    public void 申請の影響(int requestNo, String price, String route) {
        assertThat(request(requestNo).decision())
                .hasValueSatisfying(decision -> assertThat(decision.impact())
                        .contains(new AmendmentImpact("あり".equals(price), "あり".equals(route))));
    }

    /** 予約サガを追跡の開始を待つ状態にする（確定の直後と同じ）。 */
    @前提("追跡番号 {string} の予約の追跡の開始は処理中である")
    public void 追跡の開始は処理中である(String trackingNumber) {
        Booking booking = booking(trackingNumber);
        sagas.clear();
        sagas.save(BookingSaga.start(
                booking.id(), booking.trackingNumber(), booking.currentVersion().committedAt()));
    }

    @もし("^営業担当者が追跡番号 \"([^\"]*)\" の申請 (\\d+) を古い版を指定して(承認|却下)する$")
    public void 古い版を指定して判断する(String trackingNumber, int requestNo, String decision) {
        lastTrackingNumber = trackingNumber;
        lastOutcome = commandService.decide(new DecideAmendmentCommand(
                trackingNumber,
                requestNo,
                booking(trackingNumber).aggregateVersion() - 1,
                "承認".equals(decision),
                "理由",
                SALES));
    }

    @ならば("判断の結果は {string} である")
    public void 判断の結果(String result) {
        switch (result) {
            case "判断した" -> assertThat(lastOutcome).isInstanceOf(AmendmentDecisionOutcome.Decided.class);
            case "有人対応へ引き継いだ" -> assertThat(lastOutcome).isInstanceOf(AmendmentDecisionOutcome.HandedOver.class);
            case "追跡の開始を待っている" -> rejected(AmendmentDecisionRejection.TRACKING_NOT_STARTED);
            case "判断の理由が必要" -> rejected(AmendmentDecisionRejection.NOTE_REQUIRED);
            case "判断が済んでいる" -> rejected(AmendmentDecisionRejection.ALREADY_DECIDED);
            case "予約が更新されている" -> rejected(AmendmentDecisionRejection.STALE_VERSION);
            case "担当範囲の外" -> assertThat(lastOutcome).isEqualTo(new AmendmentDecisionOutcome.OutOfScope());
            case "判断する権限がない" -> assertThat(lastOutcome).isEqualTo(new AmendmentDecisionOutcome.Forbidden());
            default -> throw new IllegalArgumentException("未知の結果: " + result);
        }
    }

    @ならば("申請 {int} は {string} で、理由 {string} と判断者と判断日時 {string} が記録されている")
    public void 判断が記録されている(int requestNo, String status, String note, String decidedAt) {
        AmendmentRequest request = request(requestNo);
        assertThat(request.status())
                .isEqualTo("承認".equals(status) ? AmendmentStatus.APPROVED : AmendmentStatus.REJECTED);
        assertThat(request.decision())
                .contains(
                        new AmendmentDecision(SALES.userId().value(), new UtcInstant(Instant.parse(decidedAt)), note));
    }

    @ならば("申請 {int} は承認待ちである")
    public void 申請は承認待ち(int requestNo) {
        assertThat(request(requestNo).status()).isEqualTo(AmendmentStatus.PENDING);
        assertThat(request(requestNo).decision()).isEmpty();
    }

    private AmendmentRequest request(int requestNo) {
        return booking(lastTrackingNumber).amendmentRequests().get(requestNo - 1);
    }

    private Booking booking(String trackingNumber) {
        return bookings.findByTrackingNumber(new TrackingNumber(trackingNumber)).orElseThrow();
    }

    private void decide(String trackingNumber, int requestNo, boolean approve, String note, AuthenticatedActor actor) {
        lastTrackingNumber = trackingNumber;
        lastOutcome = commandService.decide(new DecideAmendmentCommand(
                trackingNumber, requestNo, booking(trackingNumber).aggregateVersion(), approve, note, actor));
    }

    private void rejected(AmendmentDecisionRejection rejection) {
        assertThat(lastOutcome).isEqualTo(new AmendmentDecisionOutcome.Rejected(rejection));
    }

    private static AuthenticatedActor actor(String userId, Role role, Set<CompanyId> assigned) {
        return new AuthenticatedActor(
                new UserId(UUID.fromString(userId)),
                new CompanyId(UUID.fromString("00000000-0000-0000-0000-00000000a000")),
                Set.of(role),
                "担当者",
                "A 社",
                assigned);
    }
}
