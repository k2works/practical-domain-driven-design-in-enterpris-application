package com.example.cargotracker.tracking.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.application.internal.commands.RegisterCorrectionCommand;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionRegistrationOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingRecordCommandService;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordQueryService;
import com.example.cargotracker.tracking.domain.model.TrackingFixture;
import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionRegistration;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

/** S-13 主要実績の訂正の入力・確認・登録（US-13 AC2・AC3。Bolt 73）。認可は {@code TrackingAssignedScopeSecurityIntegrationTest} で確かめる。 */
@WithAuthenticatedActor(Role.TRACKING_MANAGER)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = MilestoneCorrectionController.class)
@Import(MilestoneRegistrationControllerTest.FixedClock.class)
class MilestoneCorrectionControllerTest {

    private static final String DETAIL = "/staff/tracking-records/" + TrackingFixture.TRACKING_NUMBER.value();
    private static final String CORRECTIONS = DETAIL + "/milestones/1/corrections";
    private static final UserId REGISTRANT = new UserId(UUID.fromString("00000000-0000-0000-0000-000000073005"));

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TrackingRecordQueryService queryService;

    @MockitoBean
    TrackingRecordCommandService commandService;

    @MockitoBean
    TrackingOutOfScopeResponder outOfScope;

    @BeforeEach
    void 集荷の実績がある追跡記録を照会できる() {
        // 発生時刻は 2026-11-01 02:00:30 UTC（日本時間 11:00:30。外部原本の実績は秒を持つ）
        given(queryService.detail(any(), any())).willReturn(Optional.of(pickedUp()));
    }

    @Test
    void 入力の画面は今の値を初期値にして版を隠し項目に持つ() throws Exception {
        mockMvc.perform(get(CORRECTIONS + "/new"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>実績 1 の訂正 CTABCDEFGH2345</h1>")))
                .andExpect(content().string(matchesPattern("(?s).*value=\"PICKUP\"[^>]*checked=\"checked\".*")))
                .andExpect(content().string(containsString("value=\"JPTYO\"")))
                .andExpect(content().string(containsString("value=\"2026-11-01 11:00\"")))
                .andExpect(content().string(containsString("name=\"expectedVersion\" value=\"0\"")))
                .andExpect(content().string(containsString("訂正の理由")))
                .andExpect(content().string(containsString("確認へ進む")));
    }

    @Test
    void 承認待ちの訂正がある実績の入力の画面は詳細に戻して理由を示す() throws Exception {
        TrackingRecord pending = ((CorrectionRegistration.Registered) pickedUp()
                        .registerCorrection(
                                1,
                                new CorrectedMilestoneValue(
                                        MilestoneKind.PICKUP,
                                        new Location("KRPUS"),
                                        TrackingFixture.at("2026-11-01T02:00:00Z")),
                                "誤り",
                                REGISTRANT,
                                TrackingFixture.at("2026-11-01T03:00:00Z")))
                .trackingRecord();
        given(queryService.detail(any(), any())).willReturn(Optional.of(pending));

        mockMvc.perform(get(CORRECTIONS + "/new"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", "実績 1 は訂正できません。承認待ちの訂正があります。"));
    }

    @Test
    void ない実績の入力の画面は404() throws Exception {
        mockMvc.perform(get(DETAIL + "/milestones/9/corrections/new")).andExpect(status().isNotFound());
    }

    @Test
    void 確認の画面は今の値と訂正の値と理由を示して何も登録しない() throws Exception {
        given(commandService.checkCorrection(any(), any())).willReturn(new CorrectionRegistrationOutcome.Acceptable());

        mockMvc.perform(input(CORRECTIONS + "/confirm", "KRPUS", "2026-11-01 11:00", "場所の誤り"))
                .andExpect(status().isOk())
                .andExpect(view().name("tracking/staff/corrections/confirm"))
                .andExpect(content().string(containsString("今の値")))
                .andExpect(content().string(containsString("訂正の値")))
                .andExpect(content().string(containsString("JPTYO")))
                .andExpect(content().string(containsString("KRPUS")))
                .andExpect(content().string(containsString("場所の誤り")))
                .andExpect(content().string(containsString("承認されるまで、実績と現在状態は変わりません。")))
                .andExpect(content().string(containsString("<dt class=\"col-sm-3\">現在状態</dt>")))
                .andExpect(content().string(containsString("id=\"correction-impact\"")))
                .andExpect(content().string(containsString("現在状態: 集荷済み のまま")))
                .andExpect(content().string(containsString("<dt class=\"col-sm-3\">実行者</dt>")))
                .andExpect(content().string(containsString("訂正を登録する")))
                .andExpect(content().string(containsString("name=\"expectedVersion\" value=\"0\"")));

        verify(commandService, never()).registerCorrection(any(), any());
    }

    @Test
    void 発生時刻の欄を変えなければ秒まで元の時刻を使う() throws Exception {
        given(commandService.checkCorrection(any(), any())).willReturn(new CorrectionRegistrationOutcome.Acceptable());

        mockMvc.perform(input(CORRECTIONS + "/confirm", "KRPUS", "2026-11-01 11:00", "場所の誤り"));

        assertThat(checked().value().occurredAt()).isEqualTo(TrackingFixture.at("2026-11-01T02:00:30Z"));
    }

    @Test
    void 発生時刻の欄を変えれば入力の時刻を使う() throws Exception {
        given(commandService.checkCorrection(any(), any())).willReturn(new CorrectionRegistrationOutcome.Acceptable());

        mockMvc.perform(input(CORRECTIONS + "/confirm", "JPTYO", "2026-11-01 10:00", "時刻の誤り"));

        assertThat(checked().value().occurredAt()).isEqualTo(TrackingFixture.at("2026-11-01T01:00:00Z"));
    }

    @Test
    void 理由がなければ入力の画面に戻してエラー要約に示し入力を保持する() throws Exception {
        given(commandService.checkCorrection(any(), any()))
                .willReturn(new CorrectionRegistrationOutcome.Rejected(CorrectionRejectionReason.REASON_REQUIRED));

        mockMvc.perform(input(CORRECTIONS + "/confirm", "KRPUS", "2026-11-01 11:00", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("tracking/staff/corrections/new"))
                .andExpect(content().string(containsString("訂正の理由: 入力してください")))
                .andExpect(content().string(containsString("value=\"KRPUS\"")));
    }

    @Test
    void 値が同じと未来の時刻と長すぎる理由は項目の誤りとして示す() throws Exception {
        given(commandService.checkCorrection(any(), any()))
                .willReturn(
                        new CorrectionRegistrationOutcome.Rejected(CorrectionRejectionReason.UNCHANGED),
                        new CorrectionRegistrationOutcome.Rejected(CorrectionRejectionReason.OCCURRED_IN_FUTURE),
                        new CorrectionRegistrationOutcome.Rejected(CorrectionRejectionReason.REASON_TOO_LONG));

        mockMvc.perform(input(CORRECTIONS + "/confirm", "JPTYO", "2026-11-01 11:00", "誤り"))
                .andExpect(content().string(containsString("種類: 種類・場所・発生時刻のどれかを今の値から変えてください")));
        mockMvc.perform(input(CORRECTIONS + "/confirm", "JPTYO", "2099-11-01 11:00", "誤り"))
                .andExpect(content().string(containsString("発生時刻: いまより前の日時を入力してください")));
        mockMvc.perform(input(CORRECTIONS + "/confirm", "KRPUS", "2026-11-01 11:00", "あ"))
                .andExpect(content().string(containsString("訂正の理由: 4000 文字までで入力してください")));
    }

    @Test
    void 形式の誤りはサービスを呼ばずに入力の画面に戻す() throws Exception {
        mockMvc.perform(input(CORRECTIONS + "/confirm", "TOKYO1", "11/01", "誤り"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("入力内容に 2 件の誤りがあります")));

        verify(commandService, never()).checkCorrection(any(), any());
    }

    @Test
    void 入力に戻ると入力を保持した入力の画面を示して何も登録しない() throws Exception {
        mockMvc.perform(input(CORRECTIONS, "KRPUS", "2026-11-01 11:00", "場所の誤り").param("back", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("tracking/staff/corrections/new"))
                .andExpect(content().string(containsString("value=\"KRPUS\"")))
                .andExpect(content().string(containsString("場所の誤り")));

        verify(commandService, never()).registerCorrection(any(), any());
    }

    @Test
    void 登録すると詳細に戻して結果を示し理由の改行はそろえる() throws Exception {
        given(commandService.registerCorrection(any(), any()))
                .willReturn(new CorrectionRegistrationOutcome.Registered(1, 1));

        mockMvc.perform(input(CORRECTIONS, "KRPUS", "2026-11-01 11:00", "1 行目\r\n2 行目"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", "実績 1 の訂正（訂正 1）を登録しました。承認されるまで、実績と現在状態は変わりません。"));

        ArgumentCaptor<RegisterCorrectionCommand> command = ArgumentCaptor.forClass(RegisterCorrectionCommand.class);
        verify(commandService).registerCorrection(command.capture(), any());
        assertThat(command.getValue().reason()).isEqualTo("1 行目\n2 行目");
        assertThat(command.getValue().milestoneNo()).isEqualTo(1);
    }

    @Test
    void 競合は詳細に戻して警告を示す() throws Exception {
        given(commandService.registerCorrection(any(), any())).willReturn(new CorrectionRegistrationOutcome.Conflict());

        mockMvc.perform(input(CORRECTIONS, "KRPUS", "2026-11-01 11:00", "誤り"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", "ほかの更新が先にこの追跡記録を変更しました。最新の主要実績を確かめ、必要なら、もう一度訂正してください。"));
    }

    @Test
    void 確認の後に訂正できなくなっていれば詳細に戻して理由を示す() throws Exception {
        given(commandService.registerCorrection(any(), any()))
                .willReturn(new CorrectionRegistrationOutcome.Rejected(CorrectionRejectionReason.BOOKING_CANCELLED));

        mockMvc.perform(input(CORRECTIONS, "KRPUS", "2026-11-01 11:00", "誤り"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", "実績 1 は訂正できません。取消済みの予約の実績は訂正できません。"));
    }

    @Test
    void 役割がなければ403() throws Exception {
        given(commandService.registerCorrection(any(), any()))
                .willReturn(new CorrectionRegistrationOutcome.NotPermitted());

        mockMvc.perform(input(CORRECTIONS, "KRPUS", "2026-11-01 11:00", "誤り")).andExpect(status().isForbidden());
    }

    @Test
    void 担当範囲の外の送信は入力の誤りより先に記録して404() throws Exception {
        given(queryService.outOfScope(any(), any())).willReturn(true);
        given(outOfScope.recordAndNotFound(any(), any())).willReturn(new ResponseStatusException(HttpStatus.NOT_FOUND));

        mockMvc.perform(input(CORRECTIONS, "TOKYO1", "x", "")).andExpect(status().isNotFound());
        mockMvc.perform(input(CORRECTIONS + "/confirm", "TOKYO1", "x", ""))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("誤り"))));

        verify(commandService, never()).registerCorrection(any(), any());
    }

    private RegisterCorrectionCommand checked() {
        ArgumentCaptor<RegisterCorrectionCommand> command = ArgumentCaptor.forClass(RegisterCorrectionCommand.class);
        verify(commandService).checkCorrection(command.capture(), any());
        return command.getValue();
    }

    private static MockHttpServletRequestBuilder input(String url, String location, String occurredAt, String reason) {
        return post(url)
                .param("expectedVersion", "0")
                .param("kind", "PICKUP")
                .param("location", location)
                .param("occurredAt", occurredAt)
                .param("reason", reason);
    }

    private static TrackingRecord pickedUp() {
        TrackingRecord started = TrackingRecord.start(
                        TrackingFixture.TRACKING_NUMBER,
                        TrackingFixture.BOOKING_ID,
                        TrackingFixture.SHIPPER,
                        TrackingFixture.CONSIGNEE,
                        TrackingFixture.schedule(),
                        TrackingFixture.STARTED_AT)
                .trackingRecord();
        return started.registerMilestone(
                        MilestoneKind.PICKUP,
                        new Location("JPTYO"),
                        TrackingFixture.at("2026-11-01T02:00:30Z"),
                        new Source(SourceKind.FIELD_RECORD, "F-118", TrackingFixture.at("2026-11-01T02:10:00Z")),
                        REGISTRANT,
                        TrackingFixture.at("2026-11-01T02:10:00Z"))
                .trackingRecord();
    }
}
