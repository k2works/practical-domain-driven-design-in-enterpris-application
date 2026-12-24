package com.example.cargotracker.booking.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequestOutcome;
import com.example.cargotracker.booking.application.internal.queryservices.AmendmentApprovalLinkQueryService;
import com.example.cargotracker.booking.application.internal.queryservices.CustomerBookingPage;
import com.example.cargotracker.booking.application.internal.queryservices.CustomerBookingQueryService;
import com.example.cargotracker.booking.application.sagas.BookingSagaStatus;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.identity.infrastructure.security.TestActors;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.OutOfScopeAttemptRecorder;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.ScopedResourceKind;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** C-07 予約の詳細と変更・取消しの申請（荷主担当者。US-05 AC3、BR-07。Bolt 64）。 */
@WithAuthenticatedActor(Role.SHIPPER)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = CustomerBookingController.class)
@Import(BookingOutOfScopeResponder.class)
class CustomerBookingDetailControllerTest {

    private static final String TRACKING = "CTABCDEFGH2345";
    private static final String DETAIL = "/customer/bookings/" + TRACKING;
    private static final String REQUEST = DETAIL + "/amendment-requests/new";
    private static final String REQUEST_LINK = "href=\"" + REQUEST + "\">変更・取消しを申請する</a>";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    CustomerBookingQueryService queryService;

    @MockitoBean
    AmendmentApprovalLinkQueryService approvalLinks;

    @MockitoBean
    AmendmentCommandService commandService;

    @MockitoBean
    OutOfScopeAttemptRecorder recorder;

    private static Booking booking(BookingStatus status, TransportPhase phase, AmendmentRequest... requests) {
        Booking confirmed = Booking.confirm(
                        new BookingId(UUID.fromString("00000000-0000-0000-0000-0000000e0001")),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")))
                .booking();
        return Booking.reconstitute(
                confirmed.id(), confirmed.trackingNumber(), status, phase, confirmed.versions(), 1, List.of(requests));
    }

    private static Booking confirmedBooking(AmendmentRequest... requests) {
        return booking(BookingStatus.CONFIRMED, TransportPhase.BEFORE_PICKUP, requests);
    }

    private static AmendmentRequest pending() {
        return new AmendmentRequest(
                1,
                AmendmentKind.CHANGE,
                AmendmentStatus.PENDING,
                "揚地を変えたい",
                UUID.randomUUID(),
                new UtcInstant(Instant.parse("2026-10-09T01:00:00Z")));
    }

    private void found(Booking booking) {
        given(queryService.detail(TRACKING, TestActors.SHIPPER_COMPANY))
                .willReturn(new CustomerBookingPage.Found(booking, BookingSagaStatus.COMPLETED));
    }

    private String body(ResultActions result) throws Exception {
        return result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void 詳細は追跡番号と見積依頼と状態と予約版を示し集荷の前は申請の入口を出す() throws Exception {
        found(confirmedBooking());

        assertThat(body(mockMvc.perform(get(DETAIL))))
                .contains("<h1>予約の詳細 " + TRACKING + "</h1>")
                .contains("href=\"/customer/transport-requests/TR-2026-0001\">TR-2026-0001</a> <span>見積 1</span>")
                .contains("<dd>確定済み</dd>")
                .contains("href=\"/customer/tracking-records/" + TRACKING + "\">追跡中</a>")
                .contains("予約版 1")
                .contains("2026-10-08 09:30 Asia/Tokyo（UTC+09:00）")
                .contains("申請はありません。")
                .contains(REQUEST_LINK)
                .contains("href=\"/customer/bookings\">予約一覧へ戻る</a>");
    }

    @Test
    void 承認待ちの申請があれば内容を示して次の申請の入口を出さない() throws Exception {
        found(confirmedBooking(pending()));

        assertThat(body(mockMvc.perform(get(DETAIL))))
                .contains("<dd>確定済み</dd>")
                .contains("申請 1")
                .contains("<dd>変更</dd>")
                .contains("<dd>営業の承認待ち</dd>")
                .contains("2026-10-09 10:00 Asia/Tokyo（UTC+09:00）")
                .contains("揚地を変えたい")
                .contains("承認待ちの申請があります。営業担当者の判断をお待ちください。")
                .doesNotContain(REQUEST_LINK)
                .doesNotContain("申請はありません。");
    }

    @ParameterizedTest
    @CsvSource({"IN_TRANSIT, AFTER_PICKUP, 輸送中", "COMPLETED, COMPLETED, 輸送完了"})
    void 集荷の後の予約は引き継ぐことを案内して依頼の入口を出す(BookingStatus status, TransportPhase phase, String label) throws Exception {
        found(booking(status, phase));

        assertThat(body(mockMvc.perform(get(DETAIL))))
                .contains("<dd>" + label + "</dd>")
                .contains("集荷の後のため、通常の変更・取消しは受け付けられません。依頼は内容と理由を記録して、担当者の対応に引き継ぎます。")
                .contains("href=\"" + REQUEST + "\">変更・取消しを依頼する</a>")
                .doesNotContain(REQUEST_LINK);
    }

    @Test
    void 集荷の後の依頼の画面は引き継ぐことを示して種類と内容と理由を受ける() throws Exception {
        found(booking(BookingStatus.IN_TRANSIT, TransportPhase.AFTER_PICKUP));

        assertThat(body(mockMvc.perform(get(REQUEST))))
                .contains("集荷の後のため、通常の変更・取消しは受け付けられません。送ると内容と理由を記録し、担当者の対応に引き継ぎます。")
                .contains("value=\"CHANGE\"")
                .contains("value=\"CANCELLATION\"")
                .contains(">引き継ぎを依頼する</button>")
                .doesNotContain("営業担当者が承認するまで");
    }

    @Test
    void 集荷の後の依頼の描き直しも引き継ぐことを示す() throws Exception {
        found(booking(BookingStatus.IN_TRANSIT, TransportPhase.AFTER_PICKUP));

        assertThat(body(mockMvc.perform(
                        post(REQUEST).param("expectedVersion", "1").param("detail", "引渡し先を変えたい"))))
                .contains("申請の種類を選んでください")
                .contains(">引き継ぎを依頼する</button>");
    }

    @Test
    void 引き継いだ依頼は詳細に戻り受付番号を示す() throws Exception {
        given(commandService.request(any())).willReturn(new AmendmentRequestOutcome.HandedOver(1, "SC-2026-0001"));

        mockMvc.perform(post(REQUEST)
                        .param("expectedVersion", "1")
                        .param("kind", "CANCELLATION")
                        .param("detail", "出荷を取りやめた"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute(
                                "result",
                                "集荷の後のため、通常の手続きでは受け付けられません。内容と理由を記録し、担当者の対応に引き継ぎました（申請 1、受付番号 SC-2026-0001）。"));
    }

    @Test
    void 引き継いだ申請は受付番号と問い合わせの詳細への入口と引き継ぎの日時を示し判断の欄を出さない() throws Exception {
        found(booking(BookingStatus.IN_TRANSIT, TransportPhase.AFTER_PICKUP, handedOver()));

        assertThat(body(mockMvc.perform(get(DETAIL))))
                .contains("<dd>有人対応へ引き継ぎ</dd>")
                .contains("href=\"/customer/inquiries/SC-2026-0001\">SC-2026-0001</a>")
                .contains("引き継ぎの日時")
                .contains("2026-10-09 11:00 Asia/Tokyo（UTC+09:00）")
                .doesNotContain("判断の理由")
                .doesNotContain("判断の日時");
    }

    @Test
    void 申請の画面は開いたときの予約の版を送る() throws Exception {
        found(confirmedBooking());

        assertThat(body(mockMvc.perform(get(REQUEST)))).containsPattern("name=\"expectedVersion\" value=\"1\"");
    }

    @Test
    void 期待版のない申請は受け付けない() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(REQUEST)
                        .param("kind", "CHANGE")
                        .param("detail", "揚地を変えたい"))
                .andExpect(status().isBadRequest());

        verify(commandService, never()).request(any());
    }

    @Test
    void 入力の誤りの描き直しは送られた期待版を残して古い画面を最新にしない() throws Exception {
        found(confirmedBooking());

        assertThat(body(mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(REQUEST)
                                .param("expectedVersion", "0")
                                .param("detail", "揚地を変えたい"))))
                .contains("申請の種類を選んでください")
                .containsPattern("name=\"expectedVersion\" value=\"0\"");
    }

    @ParameterizedTest
    @CsvSource({"CONFIRMED, BEFORE_PICKUP, 申請する", "IN_TRANSIT, AFTER_PICKUP, 引き継ぎを依頼する"})
    void 古い版の申請は入力を残して最新の版で描き直し更新されたことを示す(BookingStatus status, TransportPhase phase, String button) throws Exception {
        found(booking(status, phase));
        given(commandService.request(any()))
                .willReturn(new AmendmentRequestOutcome.Rejected(AmendmentRejection.STALE_VERSION));

        assertThat(body(mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(REQUEST)
                                .param("expectedVersion", "0")
                                .param("kind", "CHANGE")
                                .param("detail", "揚地を変えたい"))))
                .contains("この予約はほかの操作で更新されています。最新の内容を確かめてから、もう一度送ってください。")
                .contains(">" + button + "</button>")
                .containsPattern("name=\"expectedVersion\" value=\"1\"")
                .containsPattern("value=\"CHANGE\"[^>]*checked")
                .containsPattern("<textarea[^>]*>揚地を変えたい</textarea>");
    }

    @Test
    void 古い版の申請で最新の状態では申請できなければ詳細に戻して更新と理由を示す() throws Exception {
        found(confirmedBooking(pending()));
        given(commandService.request(any()))
                .willReturn(new AmendmentRequestOutcome.Rejected(AmendmentRejection.STALE_VERSION));

        mockMvc.perform(post(REQUEST)
                        .param("expectedVersion", "1")
                        .param("kind", "CHANGE")
                        .param("detail", "x"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute(
                                "problem",
                                "この予約はほかの操作で更新されています。最新の内容を確かめてから、もう一度送ってください。承認待ちの申請があります。営業担当者の判断をお待ちください。"));
    }

    private static AmendmentRequest handedOver() {
        return pending()
                .handedOver(new com.example.cargotracker.booking.domain.model.valueobjects.AmendmentHandover(
                        new UtcInstant(Instant.parse("2026-10-09T02:00:00Z")), "SC-2026-0001"));
    }

    /** 荷主には判断と理由と日時を示し、判断した営業担当者は示さない（CP-65-3。Bolt 65）。 */
    @Test
    void 取り消した予約は判断の理由と日時を示し取消済みを案内して申請の入口を出さない() throws Exception {
        UUID decider = UUID.randomUUID();
        found(booking(
                BookingStatus.CANCELLED,
                TransportPhase.BEFORE_PICKUP,
                pending()
                        .decided(
                                AmendmentStatus.APPROVED,
                                new com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecision(
                                        decider, new UtcInstant(Instant.parse("2026-10-09T02:00:00Z")), "荷主の都合"))));

        assertThat(body(mockMvc.perform(get(DETAIL))))
                .contains("<dd>取消済み</dd>")
                .contains("<dd>承認</dd>")
                .contains("判断の理由")
                .contains(">荷主の都合</dd>")
                .contains("2026-10-09 11:00 Asia/Tokyo（UTC+09:00）")
                .contains("この予約は取り消されました。")
                .containsPattern("<dt>追跡の状況</dt>\\s*<dd><a [^>]*>取消済み</a></dd>")
                .doesNotContain("追跡中")
                .doesNotContain("集荷の後は")
                .doesNotContain(decider.toString())
                .doesNotContain(REQUEST_LINK);
    }

    @Test
    void 変更中の予約は合意の版と確定していない版と必要な対応と案内を示し申請の入口を出さない() throws Exception {
        Booking requested = confirmedBooking(pending());
        found(((com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult.Decided)
                        requested.approveChange(
                                1,
                                UUID.randomUUID(),
                                new UtcInstant(Instant.parse("2026-10-09T02:00:00Z")),
                                "受ける",
                                new com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact(
                                        true, false)))
                .booking());

        assertThat(body(mockMvc.perform(get(DETAIL))))
                .contains("<dd>変更中</dd>")
                .contains("予約版 1（現在の合意）")
                .contains("2026-10-08 09:30 Asia/Tokyo（UTC+09:00）")
                .contains("予約版 2（変更中）")
                .contains("版 2 はまだ確定していません。内容は再見積りと再設計で決まります。")
                .contains(">再見積りと荷主の再承認が必要です</li>")
                .doesNotContain("経路の再設計が必要です")
                .contains("この予約は変更中です。担当営業からの連絡をお待ちください。")
                .doesNotContain("集荷の後は")
                .doesNotContain(REQUEST_LINK);
    }

    @Test
    void 影響のない変更を承認した申請は影響がないことを示し版の見出しは変えない() throws Exception {
        Booking requested = confirmedBooking(pending());
        found(((com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult.Decided)
                        requested.approveChange(
                                1,
                                UUID.randomUUID(),
                                new UtcInstant(Instant.parse("2026-10-09T02:00:00Z")),
                                "受ける",
                                com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact.NONE))
                .booking());

        assertThat(body(mockMvc.perform(get(DETAIL))))
                .contains(">料金と経路に影響はありません</li>")
                .contains(">予約版 1</h2>")
                .doesNotContain("（変更中）")
                .contains(REQUEST_LINK);
    }

    @Test
    void 存在しない予約と形式の違う追跡番号は404で記録しない() throws Exception {
        given(queryService.detail(any(), any())).willReturn(new CustomerBookingPage.NotFound());

        mockMvc.perform(get(DETAIL)).andExpect(status().isNotFound());
        mockMvc.perform(get(REQUEST)).andExpect(status().isNotFound());

        verify(recorder, never()).recordOutOfScope(any(), any(), any());
    }

    @Test
    void 他社の予約の詳細は存在しない予約と同じ404にして試行を記録する() throws Exception {
        given(queryService.detail(any(), any())).willReturn(new CustomerBookingPage.OutOfScope());

        mockMvc.perform(get(DETAIL)).andExpect(status().isNotFound());

        verify(recorder)
                .recordOutOfScope(
                        any(),
                        org.mockito.ArgumentMatchers.eq(ScopedResourceKind.BOOKING),
                        org.mockito.ArgumentMatchers.eq(TRACKING));
    }

    @Test
    void 申請の画面は予約が変わらないことを示し種類と内容と理由を受ける() throws Exception {
        found(confirmedBooking());

        assertThat(body(mockMvc.perform(get(REQUEST))))
                .contains("<h1>変更・取消しの申請 " + TRACKING + "</h1>")
                .contains("申請しても予約は変わりません。営業担当者が承認するまで、現在の内容のままです。")
                .contains("申請の種類")
                .contains("value=\"CHANGE\"")
                .contains("value=\"CANCELLATION\"")
                .contains("内容と理由（必須。4,000 文字まで）")
                .contains(">申請する</button>");
    }

    @Test
    void 申請できない予約の申請の画面は詳細に戻して理由を示す() throws Exception {
        found(confirmedBooking(pending()));

        mockMvc.perform(get(REQUEST))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", "承認待ちの申請があります。営業担当者の判断をお待ちください。"));
    }

    @Test
    void 申請すると詳細に戻り受け付けたことと申請番号を示す() throws Exception {
        given(commandService.request(any())).willReturn(new AmendmentRequestOutcome.Requested(1));

        mockMvc.perform(post(REQUEST)
                        .param("expectedVersion", "1")
                        .param("kind", "CANCELLATION")
                        .param("detail", "出荷を取りやめた"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", "変更・取消しの申請を受け付けました（申請 1）。営業担当者の承認をお待ちください。"));

        ArgumentCaptor<RequestAmendmentCommand> command = ArgumentCaptor.forClass(RequestAmendmentCommand.class);
        verify(commandService).request(command.capture());
        assertThat(command.getValue().trackingNumber()).isEqualTo(TRACKING);
        assertThat(command.getValue().kind()).isEqualTo(AmendmentKind.CANCELLATION);
        assertThat(command.getValue().detail()).isEqualTo("出荷を取りやめた");
        assertThat(command.getValue().expectedVersion()).isEqualTo(1);
        assertThat(command.getValue().operator().companyId()).isEqualTo(TestActors.SHIPPER_COMPANY);
    }

    @ParameterizedTest
    @CsvSource({"''", "OTHER"})
    void 種類を選ばない申請は受け付けず入力を残して描き直す(String kind) throws Exception {
        found(confirmedBooking());

        assertThat(body(mockMvc.perform(post(REQUEST)
                        .param("expectedVersion", "1")
                        .param("kind", kind)
                        .param("detail", "出荷を取りやめた"))))
                .contains("申請の種類を選んでください")
                .containsPattern("<textarea[^>]*>出荷を取りやめた</textarea>");

        verify(commandService, never()).request(any());
    }

    @ParameterizedTest
    @CsvSource({"DETAIL_REQUIRED, 内容と理由を入力してください", "DETAIL_TOO_LONG, '内容と理由は 4,000 文字以内で入力してください'"})
    void 内容と理由の誤りは選んだ種類と入力を残して描き直す(AmendmentRejection rejection, String message) throws Exception {
        found(confirmedBooking());
        given(commandService.request(any())).willReturn(new AmendmentRequestOutcome.Rejected(rejection));

        assertThat(body(mockMvc.perform(post(REQUEST)
                        .param("expectedVersion", "1")
                        .param("kind", "CHANGE")
                        .param("detail", "揚地を変えたい"))))
                .contains(message)
                .containsPattern("value=\"CHANGE\"[^>]*checked")
                .containsPattern("<textarea[^>]*>揚地を変えたい</textarea>");
    }

    @ParameterizedTest
    @CsvSource({
        "ALREADY_PENDING, 承認待ちの申請があります。営業担当者の判断をお待ちください。",
        "NOT_BEFORE_PICKUP, 集荷の後は変更・取消しを申請できません。担当営業にご連絡ください。"
    })
    void 申請できなくなっていた予約への申請は詳細に戻して理由を示す(AmendmentRejection rejection, String message) throws Exception {
        given(commandService.request(any())).willReturn(new AmendmentRequestOutcome.Rejected(rejection));

        mockMvc.perform(post(REQUEST)
                        .param("expectedVersion", "1")
                        .param("kind", "CHANGE")
                        .param("detail", "揚地を変えたい"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", message));
    }

    @Test
    void 他社の予約への申請は404にして試行を記録しない予約への申請も404にする() throws Exception {
        given(commandService.request(any())).willReturn(new AmendmentRequestOutcome.OutOfScope());
        mockMvc.perform(post(REQUEST)
                        .param("expectedVersion", "1")
                        .param("kind", "CHANGE")
                        .param("detail", "x"))
                .andExpect(status().isNotFound());
        verify(recorder)
                .recordOutOfScope(
                        any(),
                        org.mockito.ArgumentMatchers.eq(ScopedResourceKind.BOOKING),
                        org.mockito.ArgumentMatchers.eq(TRACKING));

        given(commandService.request(any())).willReturn(new AmendmentRequestOutcome.NotFound());
        mockMvc.perform(post(REQUEST)
                        .param("expectedVersion", "1")
                        .param("kind", "CHANGE")
                        .param("detail", "x"))
                .andExpect(status().isNotFound());
    }

    /** 変更中で荷主が承認できる見積りがあれば、承認の画面へ導く（D-203。Bolt 121-2）。 */
    @Test
    void 変更中の予約は承認できる見積りがあれば承認の画面へのリンクを出す() throws Exception {
        Booking booking = booking(BookingStatus.AMENDING, TransportPhase.BEFORE_PICKUP);
        given(queryService.detail(TRACKING, TestActors.SHIPPER_COMPANY))
                .willReturn(new CustomerBookingPage.Found(booking, BookingSagaStatus.COMPLETED));
        given(approvalLinks.find(booking)).willReturn(java.util.OptionalInt.of(2));

        assertThat(body(mockMvc.perform(get(DETAIL))))
                .contains("href=\"/customer/transport-requests/"
                        + booking.transportRequestNumber()
                        + "/quotations/2/approval\"")
                .contains("承認をお待ちの見積り（見積 2）の見積りと経路を確かめる")
                .contains("経路のご承認と、料金を改めてご提示したときのご承認の 2 回に分かれます");
    }

    @Test
    void 承認できる見積りがなければ承認の画面へのリンクを出さない() throws Exception {
        given(queryService.detail(TRACKING, TestActors.SHIPPER_COMPANY))
                .willReturn(new CustomerBookingPage.Found(confirmedBooking(), BookingSagaStatus.COMPLETED));

        assertThat(body(mockMvc.perform(get(DETAIL))))
                .doesNotContain("/approval\"")
                .doesNotContain("承認をお待ちの見積り");
    }
}
