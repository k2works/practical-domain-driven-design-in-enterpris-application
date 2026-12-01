package com.example.cargotracker.tracking.interfaces.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionApprovalOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionDismissalOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingRecordCommandService;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordQueryService;
import com.example.cargotracker.tracking.domain.model.TrackingFixture;
import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionRegistration;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionApprovalRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissalRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingStatus;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** 実績の訂正の承認の画面（US-13 AC1・AC5、BR-13。Bolt 74）。認可は {@code TrackingAssignedScopeSecurityIntegrationTest} で確かめる。 */
@WithAuthenticatedActor(Role.TRACKING_MANAGER)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = CorrectionApprovalController.class)
@Import(MilestoneRegistrationControllerTest.FixedClock.class)
class CorrectionApprovalControllerTest {

    private static final String DETAIL = "/staff/tracking-records/" + TrackingFixture.TRACKING_NUMBER.value();
    private static final String CORRECTION = DETAIL + "/corrections/1";
    /** 画面を開く利用者と違う登録者。 */
    private static final UserId OTHER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000074005"));

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TrackingRecordQueryService queryService;

    @MockitoBean
    TrackingRecordCommandService commandService;

    @MockitoBean
    TrackingOutOfScopeResponder outOfScope;

    @Test
    void 承認の画面は対象と現在状態と変更内容と影響と実行者を示して承認のボタンを出す() throws Exception {
        given(queryService.detail(any(), any())).willReturn(Optional.of(pending(MilestoneKind.DELIVERY, OTHER)));

        mockMvc.perform(get(CORRECTION))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>訂正 1 の確認 CTABCDEFGH2345</h1>")))
                .andExpect(content().string(containsString("実績 1")))
                .andExpect(content().string(containsString("ほかの追跡管理者が登録した訂正")))
                .andExpect(content().string(containsString("<dt class=\"col-sm-3\">現在状態</dt>")))
                .andExpect(content().string(containsString("今の値と訂正の値")))
                .andExpect(content().string(containsString("現在状態: 目的地到着 → 引渡し済み")))
                .andExpect(content().string(containsString("予約の状態を輸送完了に進めます。")))
                .andExpect(content().string(containsString("<dt class=\"col-sm-3\">実行者</dt>")))
                .andExpect(content().string(containsString("記録の誤り")))
                .andExpect(content().string(containsString("name=\"expectedVersion\" value=\"0\"")))
                .andExpect(content().string(containsString("訂正を承認する")));
    }

    @Test
    @WithAuthenticatedActor(Role.TRACKING_MANAGER)
    void 登録者本人には別の追跡管理者の確認が必要と示して承認のボタンを出さない() throws Exception {
        // WithAuthenticatedActor の利用者の ID を登録者にする
        given(queryService.detail(any(), any()))
                .willAnswer(invocation -> Optional.of(pending(
                        MilestoneKind.DELIVERY,
                        invocation
                                .<com.example.cargotracker.shared.domain.AuthenticatedActor>getArgument(1)
                                .userId())));

        mockMvc.perform(get(CORRECTION))
                .andExpect(content().string(containsString("あなたが登録した訂正")))
                .andExpect(content().string(containsString("別の追跡管理者の確認が必要です。")))
                .andExpect(content().string(not(containsString("訂正を承認する</button>"))));
    }

    @Test
    void 反映すると採用の引渡しや集荷がなくなる訂正は理由を示して承認のボタンを出さない() throws Exception {
        TrackingRecord pickedUp = registeredMilestone(MilestoneKind.PICKUP);
        given(queryService.detail(any(), any()))
                .willReturn(Optional.of(corrected(pickedUp, MilestoneKind.RECEIPT_AT_ORIGIN, OTHER)));

        mockMvc.perform(get(CORRECTION))
                .andExpect(content().string(containsString("反映すると採用の集荷がなくなり、予約の状態を戻せないので承認できません。担当の営業担当者に連絡してください。")))
                .andExpect(content().string(not(containsString("訂正を承認する</button>"))));
    }

    @Test
    void ない訂正の画面は404() throws Exception {
        given(queryService.detail(any(), any())).willReturn(Optional.of(pending(MilestoneKind.DELIVERY, OTHER)));

        mockMvc.perform(get(DETAIL + "/corrections/2")).andExpect(status().isNotFound());
    }

    @Test
    void 承認すると詳細に戻して結果を示す() throws Exception {
        given(commandService.approveCorrection(any(), eq(1), eq(0L), any()))
                .willReturn(new CorrectionApprovalOutcome.Approved(1, 1, TrackingStatus.DELIVERED));

        mockMvc.perform(post(CORRECTION + "/approval").param("expectedVersion", "0"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", "訂正 1 を承認しました。現在状態は「引渡し済み」です。"));
    }

    @Test
    void 競合と拒否は詳細に戻して警告を示し役割がなければ403() throws Exception {
        given(commandService.approveCorrection(any(), anyInt(), anyLong(), any()))
                .willReturn(
                        new CorrectionApprovalOutcome.Conflict(),
                        new CorrectionApprovalOutcome.Rejected(CorrectionApprovalRejectionReason.SELF_APPROVAL),
                        new CorrectionApprovalOutcome.NotPermitted());

        mockMvc.perform(post(CORRECTION + "/approval").param("expectedVersion", "0"))
                .andExpect(flash().attribute("problem", "ほかの更新が先にこの追跡記録を変更しました。最新の内容を確かめ、必要なら、もう一度承認してください。"));
        mockMvc.perform(post(CORRECTION + "/approval").param("expectedVersion", "0"))
                .andExpect(flash().attribute("problem", "訂正 1 は承認できません。別の追跡管理者の確認が必要です。あなたが登録した訂正は承認できません。"));
        mockMvc.perform(post(CORRECTION + "/approval").param("expectedVersion", "0"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 担当範囲の外の承認は記録して404() throws Exception {
        given(queryService.outOfScope(any(), any())).willReturn(true);
        given(outOfScope.recordAndNotFound(any(), any())).willReturn(new ResponseStatusException(HttpStatus.NOT_FOUND));

        mockMvc.perform(post(CORRECTION + "/approval").param("expectedVersion", "0"))
                .andExpect(status().isNotFound());

        verify(commandService, never()).approveCorrection(any(), anyInt(), anyLong(), any());
    }

    @Test
    void 承認できる画面にも承認できない画面にも却下の理由の欄と却下のボタンを出す() throws Exception {
        given(queryService.detail(any(), any()))
                .willReturn(
                        Optional.of(pending(MilestoneKind.DELIVERY, OTHER)),
                        Optional.of(corrected(
                                registeredMilestone(MilestoneKind.PICKUP), MilestoneKind.RECEIPT_AT_ORIGIN, OTHER)));

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(get(CORRECTION))
                    .andExpect(content().string(containsString("却下の理由")))
                    .andExpect(content().string(containsString("訂正を却下する")))
                    .andExpect(content().string(not(containsString("却下すると、取り下げになります。"))));
        }
    }

    @Test
    void 登録者本人の画面は却下が取り下げになることを示す() throws Exception {
        given(queryService.detail(any(), any()))
                .willAnswer(invocation -> Optional.of(pending(
                        MilestoneKind.DELIVERY,
                        invocation
                                .<com.example.cargotracker.shared.domain.AuthenticatedActor>getArgument(1)
                                .userId())));

        mockMvc.perform(get(CORRECTION))
                .andExpect(content().string(containsString("却下すると、取り下げになります。")))
                .andExpect(content().string(containsString("訂正を却下する")));
    }

    @Test
    void 却下すると詳細に戻して結果を示し理由の改行はそろえる() throws Exception {
        given(commandService.dismissCorrection(any(), eq(1), eq(0L), eq("1 行目\n2 行目"), any()))
                .willReturn(new CorrectionDismissalOutcome.Dismissed(1, 1));

        mockMvc.perform(post(CORRECTION + "/rejection")
                        .param("expectedVersion", "0")
                        .param("rejectionReason", " 1 行目\r\n2 行目 "))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", "訂正 1 を却下しました。同じ実績の次の訂正を登録できます。"));
    }

    @Test
    void 理由の誤りは同じ画面にエラー要約と入力を示す() throws Exception {
        given(queryService.detail(any(), any())).willReturn(Optional.of(pending(MilestoneKind.DELIVERY, OTHER)));
        given(commandService.dismissCorrection(any(), anyInt(), anyLong(), any(), any()))
                .willReturn(
                        new CorrectionDismissalOutcome.Refused(CorrectionDismissalRefusal.REASON_REQUIRED),
                        new CorrectionDismissalOutcome.Refused(CorrectionDismissalRefusal.REASON_TOO_LONG));

        mockMvc.perform(post(CORRECTION + "/rejection")
                        .param("expectedVersion", "0")
                        .param("rejectionReason", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("却下の理由: 入力してください")))
                .andExpect(content().string(containsString("id=\"error-summary\"")));
        mockMvc.perform(post(CORRECTION + "/rejection")
                        .param("expectedVersion", "0")
                        .param("rejectionReason", "長い理由"))
                .andExpect(content().string(containsString("却下の理由: 4000 文字までで入力してください")))
                .andExpect(content().string(containsString("長い理由</textarea>")));
    }

    @Test
    void 却下の競合と判断済みは詳細に戻して警告を示し役割がなければ403() throws Exception {
        given(commandService.dismissCorrection(any(), anyInt(), anyLong(), any(), any()))
                .willReturn(
                        new CorrectionDismissalOutcome.Conflict(),
                        new CorrectionDismissalOutcome.Refused(CorrectionDismissalRefusal.NOT_PENDING),
                        new CorrectionDismissalOutcome.NotPermitted());

        mockMvc.perform(post(CORRECTION + "/rejection")
                        .param("expectedVersion", "0")
                        .param("rejectionReason", "理由"))
                .andExpect(flash().attribute("problem", "ほかの更新が先にこの追跡記録を変更しました。最新の内容を確かめ、必要なら、もう一度却下してください。"));
        mockMvc.perform(post(CORRECTION + "/rejection")
                        .param("expectedVersion", "0")
                        .param("rejectionReason", "理由"))
                .andExpect(flash().attribute("problem", "訂正 1 は却下できません。この訂正は承認待ちではありません。"));
        mockMvc.perform(post(CORRECTION + "/rejection")
                        .param("expectedVersion", "0")
                        .param("rejectionReason", "理由"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 完了した追跡の承認の画面は反映しても完了のままと示して承認のボタンを出し完了していなければ示さない() throws Exception {
        TrackingRecord delivered = registeredMilestone(MilestoneKind.PICKUP)
                .registerMilestone(
                        MilestoneKind.DELIVERY,
                        new Location("JPTYO"),
                        TrackingFixture.at("2026-11-01T02:05:00Z"),
                        new Source(SourceKind.FIELD_RECORD, "F-2", TrackingFixture.at("2026-11-01T02:10:00Z")),
                        OTHER,
                        TrackingFixture.at("2026-11-01T02:10:00Z"))
                .trackingRecord();
        TrackingRecord correctedPickup = ((CorrectionRegistration.Registered) delivered.registerCorrection(
                        1,
                        new CorrectedMilestoneValue(
                                MilestoneKind.PICKUP,
                                new Location("KRPUS"),
                                TrackingFixture.at("2026-11-01T02:00:30Z")),
                        "港の誤り",
                        OTHER,
                        TrackingFixture.at("2026-11-01T03:00:00Z")))
                .trackingRecord();
        given(queryService.detail(any(), any()))
                .willReturn(Optional.of(correctedPickup), Optional.of(pending(MilestoneKind.DELIVERY, OTHER)));

        mockMvc.perform(get(CORRECTION))
                .andExpect(content().string(containsString("この追跡は完了しています。反映しても、完了のままです。")))
                .andExpect(content().string(containsString("訂正を承認する")));
        mockMvc.perform(get(CORRECTION)).andExpect(content().string(not(containsString("この追跡は完了しています。"))));
    }

    private static TrackingRecord pending(MilestoneKind correctedKind, UserId registrant) {
        return corrected(registeredMilestone(MilestoneKind.ARRIVAL), correctedKind, registrant);
    }

    private static TrackingRecord corrected(TrackingRecord current, MilestoneKind kind, UserId registrant) {
        return ((CorrectionRegistration.Registered) current.registerCorrection(
                        1,
                        new CorrectedMilestoneValue(
                                kind, new Location("JPTYO"), TrackingFixture.at("2026-11-01T02:00:00Z")),
                        "記録の誤り",
                        registrant,
                        TrackingFixture.at("2026-11-01T03:00:00Z")))
                .trackingRecord();
    }

    private static TrackingRecord registeredMilestone(MilestoneKind kind) {
        return TrackingRecord.start(
                        TrackingFixture.TRACKING_NUMBER,
                        TrackingFixture.BOOKING_ID,
                        TrackingFixture.SHIPPER,
                        TrackingFixture.CONSIGNEE,
                        TrackingFixture.schedule(),
                        TrackingFixture.STARTED_AT)
                .trackingRecord()
                .registerMilestone(
                        kind,
                        new Location("JPTYO"),
                        TrackingFixture.at("2026-11-01T02:00:30Z"),
                        new Source(SourceKind.FIELD_RECORD, "F-1", TrackingFixture.at("2026-11-01T02:10:00Z")),
                        OTHER,
                        TrackingFixture.at("2026-11-01T02:10:00Z"))
                .trackingRecord();
    }
}
