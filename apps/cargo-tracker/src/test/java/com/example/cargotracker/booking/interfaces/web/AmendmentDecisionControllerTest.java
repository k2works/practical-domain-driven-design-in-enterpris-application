package com.example.cargotracker.booking.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentDecisionOutcome;
import com.example.cargotracker.booking.application.internal.queryservices.AmendmentDecisionPage;
import com.example.cargotracker.booking.application.internal.queryservices.BookingQueryService;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecision;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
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
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** S-24 から開く、変更・取消しの申請の判断の画面（US-05 AC5、B-INV-10。Bolt 65）。 */
@WithAuthenticatedActor(Role.SALES)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = AmendmentDecisionController.class)
@Import(BookingOutOfScopeResponder.class)
class AmendmentDecisionControllerTest {

    private static final String TRACKING = "CTABCDEFGH2345";
    private static final String DETAIL = "/staff/bookings/" + TRACKING;
    private static final String DECISION = DETAIL + "/amendment-requests/1/decision";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    BookingQueryService queryService;

    @MockitoBean
    AmendmentCommandService commandService;

    @MockitoBean
    OutOfScopeAttemptRecorder recorder;

    private static AmendmentRequest request(AmendmentKind kind) {
        return new AmendmentRequest(
                1,
                kind,
                AmendmentStatus.PENDING,
                "出荷を取りやめた",
                UUID.randomUUID(),
                new UtcInstant(Instant.parse("2026-10-09T01:00:00Z")));
    }

    private static Booking booking(AmendmentRequest request) {
        Booking confirmed = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")))
                .booking();
        return Booking.reconstitute(
                confirmed.id(),
                confirmed.trackingNumber(),
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                confirmed.versions(),
                1,
                List.of(request));
    }

    private void pageIs(AmendmentRequest request) {
        given(queryService.amendmentDecision(eq(TRACKING), eq(1), any()))
                .willReturn(new AmendmentDecisionPage.Found(booking(request), request));
    }

    private String body(ResultActions result) throws Exception {
        return result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void 取消しの申請の判断の画面は申請の内容と承認と却下と取り消せないことの確認を示す() throws Exception {
        pageIs(request(AmendmentKind.CANCELLATION));

        assertThat(body(mockMvc.perform(get(DECISION))))
                .contains("<h1>申請 1 の判断 " + TRACKING + "</h1>")
                .contains(">取消し</dd>")
                .contains(">出荷を取りやめた</dd>")
                .contains("2026-10-09 10:00 Asia/Tokyo（UTC+09:00）（UTC 2026-10-09 01:00）")
                .contains("取消しを承認すると予約は取消済みになり、元に戻せません。")
                .contains("value=\"APPROVE\"")
                .contains("value=\"REJECT\"")
                .contains("判断の理由（必須。4,000 文字まで。荷主にも示します）")
                .contains("承認すると取り消せないことを確かめました（承認するとき）")
                .contains(">判断を記録する</button>");
    }

    @Test
    void 変更の申請の判断の画面は料金と経路への影響の欄と戻せないことを示し確認のチェックは置かない() throws Exception {
        pageIs(request(AmendmentKind.CHANGE));

        assertThat(body(mockMvc.perform(get(DECISION))))
                .contains(
                        "料金か経路に影響する変更を承認すると、予約は変更中になります。予約の詳細から、経路に影響する変更は経路の再設計が確定した後に、料金に影響する変更は新しい料金で再見積りして荷主が再承認した後に、確定済みに戻せます（両方に影響する変更は、経路が先です）。")
                .contains("value=\"APPROVE\"")
                .contains("value=\"REJECT\"")
                .contains("承認するときの影響（影響がなければ、どちらも選びません）")
                .contains("料金に影響する（再見積りと荷主の再承認が必要）")
                .contains("経路に影響する（経路の再設計が必要）")
                .doesNotContain("name=\"confirm\"");
    }

    @ParameterizedTest
    @CsvSource({
        "yes, '', true, false, AMENDING, '申請 1 を承認し、予約を変更中にしました'",
        "'', yes, false, true, AMENDING, '申請 1 を承認し、予約を変更中にしました'",
        "'', '', false, false, CONFIRMED, 申請 1 を承認しました（予約は確定済みのままです）"
    })
    void 変更の承認は確認のチェックがなくても影響を渡して記録し結果を示す(
            String price,
            String route,
            boolean priceAffected,
            boolean routeAffected,
            BookingStatus status,
            String result)
            throws Exception {
        pageIs(request(AmendmentKind.CHANGE));
        given(commandService.decide(any())).willReturn(new AmendmentDecisionOutcome.Decided(status));

        mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", "APPROVE")
                        .param("note", "受ける")
                        .param("priceAffected", price)
                        .param("routeAffected", route))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", result));

        ArgumentCaptor<DecideAmendmentCommand> command = ArgumentCaptor.forClass(DecideAmendmentCommand.class);
        verify(commandService).decide(command.capture());
        assertThat(command.getValue().priceAffected()).isEqualTo(priceAffected);
        assertThat(command.getValue().routeAffected()).isEqualTo(routeAffected);
    }

    @Test
    void 判断の済んだ申請の画面は詳細に戻して理由を示す() throws Exception {
        pageIs(request(AmendmentKind.CANCELLATION)
                .decided(
                        AmendmentStatus.REJECTED,
                        new AmendmentDecision(UUID.randomUUID(), new UtcInstant(Instant.EPOCH), "却下")));

        mockMvc.perform(get(DECISION))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", "申請 1 は判断が済んでいます"));
    }

    @Test
    void ない予約と申請は404で記録せず担当の外は404で記録する() throws Exception {
        given(queryService.amendmentDecision(any(), org.mockito.ArgumentMatchers.anyInt(), any()))
                .willReturn(new AmendmentDecisionPage.NotFound());
        mockMvc.perform(get(DECISION)).andExpect(status().isNotFound());
        verify(recorder, never()).recordOutOfScope(any(), any(), any());

        given(queryService.amendmentDecision(any(), org.mockito.ArgumentMatchers.anyInt(), any()))
                .willReturn(new AmendmentDecisionPage.OutOfScope());
        mockMvc.perform(get(DECISION)).andExpect(status().isNotFound());
        verify(recorder).recordOutOfScope(any(), eq(ScopedResourceKind.BOOKING), eq(TRACKING));
    }

    @ParameterizedTest
    @CsvSource({"APPROVE, true, CANCELLED, '申請 1 を承認し、予約を取り消しました'", "REJECT, false, CONFIRMED, 申請 1 を却下しました"})
    void 判断を記録すると詳細に戻り結果を示す(String decision, boolean approve, BookingStatus status, String result) throws Exception {
        given(commandService.decide(any())).willReturn(new AmendmentDecisionOutcome.Decided(status));

        mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", decision)
                        .param("note", "荷主の都合")
                        .param("confirm", "yes"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", result));

        ArgumentCaptor<DecideAmendmentCommand> command = ArgumentCaptor.forClass(DecideAmendmentCommand.class);
        verify(commandService).decide(command.capture());
        assertThat(command.getValue().trackingNumber()).isEqualTo(TRACKING);
        assertThat(command.getValue().requestNo()).isEqualTo(1);
        assertThat(command.getValue().approve()).isEqualTo(approve);
        assertThat(command.getValue().note()).isEqualTo("荷主の都合");
    }

    @ParameterizedTest
    @CsvSource({"'', 承認か却下を選んでください", "APPROVE, '取り消せないことを確かめて、チェックを入れてください'"})
    void 選んでいないか承認の確認がなければ受け付けず入力を残して描き直す(String decision, String message) throws Exception {
        pageIs(request(AmendmentKind.CANCELLATION));

        assertThat(body(mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", decision)
                        .param("note", "荷主の都合"))))
                .contains(message)
                .containsPattern("<textarea[^>]*>荷主の都合</textarea>");

        verify(commandService, never()).decide(any());
    }

    @Test
    void 却下は確認のチェックがなくても記録する() throws Exception {
        given(commandService.decide(any())).willReturn(new AmendmentDecisionOutcome.Decided(BookingStatus.CONFIRMED));

        mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", "REJECT")
                        .param("note", "手配済み"))
                .andExpect(redirectedUrl(DETAIL));
    }

    @ParameterizedTest
    @CsvSource({"NOTE_REQUIRED, 判断の理由を入力してください", "NOTE_TOO_LONG, '判断の理由は 4,000 文字以内で入力してください'"})
    void 判断の理由の誤りは描き直す(AmendmentDecisionRejection rejection, String message) throws Exception {
        pageIs(request(AmendmentKind.CANCELLATION));
        given(commandService.decide(any())).willReturn(new AmendmentDecisionOutcome.Rejected(rejection));

        assertThat(body(mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", "REJECT")
                        .param("note", "x"))))
                .contains(message)
                .containsPattern("value=\"REJECT\"[^>]*checked");
    }

    @ParameterizedTest
    @EnumSource(
            value = AmendmentDecisionRejection.class,
            names = {"NOTE_REQUIRED", "NOTE_TOO_LONG", "STALE_VERSION"},
            mode = EnumSource.Mode.EXCLUDE)
    void 判断できなくなっていた申請は詳細に戻して理由を示す(AmendmentDecisionRejection rejection) throws Exception {
        pageIs(request(AmendmentKind.CANCELLATION));
        given(commandService.decide(any())).willReturn(new AmendmentDecisionOutcome.Rejected(rejection));
        String message =
                switch (rejection) {
                    case ALREADY_DECIDED -> "申請 1 は判断が済んでいます";
                    case NOT_CANCELLATION -> "申請の種類が違います";
                    case NOT_CHANGE -> "申請の種類が違います";
                    case NOT_BEFORE_PICKUP, CARGO_MOVED -> "集荷の実績があるため、取消しを承認できません。申請は承認待ちのままです。有人の例外対応で扱ってください。";
                    case TRACKING_NOT_STARTED -> "追跡の開始を待っているため、取消しを承認できません。追跡の開始が完了してから、もう一度判断してください。";
                    case NOTE_REQUIRED, NOTE_TOO_LONG, STALE_VERSION -> throw new IllegalStateException();
                };

        mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", "APPROVE")
                        .param("note", "x")
                        .param("confirm", "yes"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", message));
    }

    @Test
    void 追跡の開始の前に変更を承認しようとすると変更を承認できないと示す() throws Exception {
        pageIs(request(AmendmentKind.CHANGE));
        given(commandService.decide(any()))
                .willReturn(new AmendmentDecisionOutcome.Rejected(AmendmentDecisionRejection.TRACKING_NOT_STARTED));

        mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", "APPROVE")
                        .param("note", "x"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", "追跡の開始を待っているため、変更を承認できません。追跡の開始が完了してから、もう一度判断してください。"));
    }

    @Test
    void 承認の時点で引き継いだら詳細に戻り理由と受付番号を示す() throws Exception {
        pageIs(request(AmendmentKind.CANCELLATION));
        given(commandService.decide(any())).willReturn(new AmendmentDecisionOutcome.HandedOver("SC-2026-0001"));

        mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", "APPROVE")
                        .param("note", "x")
                        .param("confirm", "yes"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", "集荷の実績があるため承認せず、申請 1 を有人対応へ引き継ぎました（受付番号 SC-2026-0001）"));
    }

    @Test
    void 判断の画面は開いたときの予約の版を送りコマンドに渡す() throws Exception {
        pageIs(request(AmendmentKind.CANCELLATION));
        given(commandService.decide(any())).willReturn(new AmendmentDecisionOutcome.Decided(BookingStatus.CONFIRMED));

        assertThat(body(mockMvc.perform(get(DECISION)))).containsPattern("name=\"expectedVersion\" value=\"1\"");
        mockMvc.perform(post(DECISION)
                .param("expectedVersion", "1")
                .param("decision", "REJECT")
                .param("note", "x"));

        ArgumentCaptor<DecideAmendmentCommand> command = ArgumentCaptor.forClass(DecideAmendmentCommand.class);
        verify(commandService).decide(command.capture());
        assertThat(command.getValue().expectedVersion()).isEqualTo(1);
    }

    @Test
    void 古い版の判断は入力を残し確認のチェックを外して最新の版で描き直す() throws Exception {
        pageIs(request(AmendmentKind.CANCELLATION));
        given(commandService.decide(any()))
                .willReturn(new AmendmentDecisionOutcome.Rejected(AmendmentDecisionRejection.STALE_VERSION));

        assertThat(body(mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(DECISION)
                                .param("expectedVersion", "0")
                                .param("decision", "APPROVE")
                                .param("confirm", "yes")
                                .param("note", "荷主の都合"))))
                .contains("この予約はほかの操作で更新されています。最新の内容を確かめてから、もう一度送ってください。")
                .containsPattern("name=\"expectedVersion\" value=\"1\"")
                .containsPattern("value=\"APPROVE\"[^>]*checked")
                .containsPattern("<textarea[^>]*>荷主の都合</textarea>")
                .doesNotContainPattern("name=\"confirm\"[^>]*checked");
    }

    @Test
    void 確認のない承認の描き直しは送られた期待版を残す() throws Exception {
        pageIs(request(AmendmentKind.CANCELLATION));

        assertThat(body(mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(DECISION)
                                .param("expectedVersion", "0")
                                .param("decision", "APPROVE")
                                .param("note", "x"))))
                .containsPattern("name=\"expectedVersion\" value=\"0\"");

        verify(commandService, never()).decide(any());
    }

    @Test
    void 判断の結果が対象なしと権限なしと担当の外なら404か403にする() throws Exception {
        given(commandService.decide(any())).willReturn(new AmendmentDecisionOutcome.NotFound());
        mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", "REJECT")
                        .param("note", "x"))
                .andExpect(status().isNotFound());
        given(commandService.decide(any())).willReturn(new AmendmentDecisionOutcome.Forbidden());
        mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", "REJECT")
                        .param("note", "x"))
                .andExpect(status().isForbidden());
        given(commandService.decide(any())).willReturn(new AmendmentDecisionOutcome.OutOfScope());
        mockMvc.perform(post(DECISION)
                        .param("expectedVersion", "1")
                        .param("decision", "REJECT")
                        .param("note", "x"))
                .andExpect(status().isNotFound());
        verify(recorder).recordOutOfScope(any(), eq(ScopedResourceKind.BOOKING), eq(TRACKING));
    }
}
