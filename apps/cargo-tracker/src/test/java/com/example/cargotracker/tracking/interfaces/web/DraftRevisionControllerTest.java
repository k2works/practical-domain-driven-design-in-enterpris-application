package com.example.cargotracker.tracking.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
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
import com.example.cargotracker.tracking.application.internal.commands.ReviseDraftCommand;
import com.example.cargotracker.tracking.application.internal.commandservices.DraftRevisionOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingRecordCommandService;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordQueryService;
import com.example.cargotracker.tracking.domain.model.TrackingFixture;
import com.example.cargotracker.tracking.domain.model.aggregates.ExternalMilestoneReceipt;
import com.example.cargotracker.tracking.domain.model.aggregates.MilestoneAdoption;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevisionRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalMilestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalOrigin;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** S-13 下書き実績の修正（US-13 AC4。Bolt 75）。認可は {@code TrackingAssignedScopeSecurityIntegrationTest} で確かめる。 */
@WithAuthenticatedActor(Role.TRACKING_MANAGER)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = DraftRevisionController.class)
@Import(MilestoneRegistrationControllerTest.FixedClock.class)
class DraftRevisionControllerTest {

    private static final String DETAIL = "/staff/tracking-records/" + TrackingFixture.TRACKING_NUMBER.value();
    private static final String REVISION = DETAIL + "/milestones/1/revision";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TrackingRecordQueryService queryService;

    @MockitoBean
    TrackingRecordCommandService commandService;

    @MockitoBean
    TrackingOutOfScopeResponder outOfScope;

    @BeforeEach
    void 下書きがある追跡記録を照会できる() {
        // 発生時刻は 2026-11-01 02:00:30 UTC（日本時間 11:00:30。外部原本の実績は秒を持つ）
        given(queryService.detail(any(), any())).willReturn(Optional.of(drafted()));
    }

    @Test
    void 入力の画面は今の値を初期値にして版を隠し項目に持ち理由を求めない() throws Exception {
        mockMvc.perform(get(REVISION))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>実績 1 の下書きを直す CTABCDEFGH2345</h1>")))
                .andExpect(content().string(matchesPattern("(?s).*value=\"DEPARTURE\"[^>]*checked=\"checked\".*")))
                .andExpect(content().string(containsString("value=\"JPTYO\"")))
                .andExpect(content().string(containsString("value=\"2026-11-01 11:00\"")))
                .andExpect(content().string(containsString("name=\"expectedVersion\" value=\"0\"")))
                .andExpect(content().string(containsString("取り込んだ値は消さずに残し、直した値と直した時刻を記録します。")))
                .andExpect(content().string(containsString("下書きを直す</button>")))
                .andExpect(result ->
                        assertThat(result.getResponse().getContentAsString()).doesNotContain("name=\"reason\""));
    }

    @Test
    void 採用した実績の入力の画面は詳細に戻して理由を示しない実績は404() throws Exception {
        TrackingRecord adopted = ((MilestoneAdoption.Adopted) drafted()
                        .adoptCandidate(1, new UserId(UUID.randomUUID()), TrackingFixture.at("2026-11-01T03:00:00Z")))
                .trackingRecord();
        given(queryService.detail(any(), any())).willReturn(Optional.of(adopted));

        mockMvc.perform(get(REVISION))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", "実績 1 の下書きは直せません。直せるのは採用の候補の下書きだけです。"));
        mockMvc.perform(get(DETAIL + "/milestones/9/revision")).andExpect(status().isNotFound());
    }

    @Test
    void 直すと詳細に戻して結果を示し場所は大文字にして欄を変えない時刻は秒まで元のまま() throws Exception {
        given(commandService.reviseDraft(any(), any())).willReturn(new DraftRevisionOutcome.Revised(1));

        mockMvc.perform(input("jpyok", "2026-11-01 11:00"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", "実績 1 の下書きを直しました。内容を確かめて採用してください。"));

        ArgumentCaptor<ReviseDraftCommand> command = ArgumentCaptor.forClass(ReviseDraftCommand.class);
        verify(commandService).reviseDraft(command.capture(), any());
        assertThat(command.getValue().value().location()).isEqualTo(new Location("JPYOK"));
        assertThat(command.getValue().value().occurredAt()).isEqualTo(TrackingFixture.at("2026-11-01T02:00:30Z"));
    }

    @Test
    void 形式の誤りはエラー要約と入力を示して直さない() throws Exception {
        mockMvc.perform(input("X", "きのう"))
                .andExpect(status().isOk())
                .andExpect(view().name("tracking/staff/revisions/new"))
                .andExpect(content().string(containsString("入力内容に 2 件の誤りがあります")))
                .andExpect(content().string(containsString("value=\"きのう\"")));

        verify(commandService, never()).reviseDraft(any(), any());
    }

    @Test
    void 値が同じと未来の時刻は項目の誤りにする() throws Exception {
        given(commandService.reviseDraft(any(), any()))
                .willReturn(
                        new DraftRevisionOutcome.Refused(DraftRevisionRefusal.UNCHANGED),
                        new DraftRevisionOutcome.Refused(DraftRevisionRefusal.OCCURRED_IN_FUTURE));

        mockMvc.perform(input("JPTYO", "2026-11-01 11:00"))
                .andExpect(content().string(containsString("種類: 種類・場所・発生時刻のどれかを今の値から変えてください")));
        mockMvc.perform(input("JPTYO", "2999-01-01 00:00"))
                .andExpect(content().string(containsString("発生時刻: いまより前の日時を入力してください")));
    }

    @Test
    void 競合と直せなくなった下書きは詳細に戻して警告を示し役割がなければ403() throws Exception {
        given(commandService.reviseDraft(any(), any()))
                .willReturn(
                        new DraftRevisionOutcome.Conflict(),
                        new DraftRevisionOutcome.Refused(DraftRevisionRefusal.BOOKING_CANCELLED),
                        new DraftRevisionOutcome.NotPermitted(),
                        new DraftRevisionOutcome.NotFound());

        mockMvc.perform(input("JPYOK", "2026-11-01 11:00"))
                .andExpect(flash().attribute("problem", "ほかの更新が先にこの追跡記録を変更しました。最新の主要実績を確かめ、必要なら、もう一度直してください。"));
        mockMvc.perform(input("JPYOK", "2026-11-01 11:00"))
                .andExpect(flash().attribute("problem", "実績 1 の下書きは直せません。取消済みの予約の追跡です。"));
        mockMvc.perform(input("JPYOK", "2026-11-01 11:00")).andExpect(status().isForbidden());
        mockMvc.perform(input("JPYOK", "2026-11-01 11:00")).andExpect(status().isNotFound());
    }

    private static MockHttpServletRequestBuilder input(String location, String occurredAt) {
        return post(REVISION)
                .param("expectedVersion", "0")
                .param("kind", "DEPARTURE")
                .param("location", location)
                .param("occurredAt", occurredAt);
    }

    private static TrackingRecord drafted() {
        TrackingRecord started = TrackingRecord.start(
                        TrackingFixture.TRACKING_NUMBER,
                        TrackingFixture.BOOKING_ID,
                        TrackingFixture.SHIPPER,
                        TrackingFixture.CONSIGNEE,
                        TrackingFixture.schedule(),
                        TrackingFixture.STARTED_AT)
                .trackingRecord();
        return ((ExternalMilestoneReceipt.Received) started.receiveExternalMilestone(
                        new ExternalMilestone(
                                TrackingFixture.TRACKING_NUMBER,
                                MilestoneKind.DEPARTURE,
                                new Location("JPTYO"),
                                TrackingFixture.at("2026-11-01T02:00:30Z"),
                                new Source(
                                        SourceKind.EXTERNAL_RECORD,
                                        "r-75-web",
                                        TrackingFixture.at("2026-11-01T02:10:00Z")),
                                new ExternalOrigin(
                                        UUID.randomUUID(), "MS-0001", TrackingFixture.at("2026-11-01T02:10:00Z")),
                                new UserId(UUID.randomUUID())),
                        TrackingFixture.at("2026-11-01T02:10:00Z")))
                .trackingRecord();
    }
}
