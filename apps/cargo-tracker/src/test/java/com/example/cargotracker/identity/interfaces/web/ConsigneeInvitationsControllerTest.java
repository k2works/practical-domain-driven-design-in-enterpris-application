package com.example.cargotracker.identity.interfaces.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeAcceptanceOutcome;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeAcceptanceService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationsQueryService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationsView;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.OutOfScopeAttemptRecorder;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.ScopedResourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 荷受人の招待（C-12。US-19 AC2。W14 の Bolt 91）。認証・認可はセキュリティの統合テストで確かめる。 */
@WithAuthenticatedActor(Role.CONSIGNEE)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = ConsigneeInvitationsController.class)
@Import(IdentityOutOfScopeResponder.class)
class ConsigneeInvitationsControllerTest {

    private static final UtcInstant AT = new UtcInstant(Instant.parse("2026-12-07T01:00:00Z"));
    private static final String TRACKING = "CTABCDEFGH2345";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ConsigneeAcceptanceService acceptanceService;

    @MockitoBean
    ConsigneeInvitationsQueryService queryService;

    @MockitoBean
    OutOfScopeAttemptRecorder recorder;

    private static AccessGrant invited() {
        return AccessGrant.invite(
                UUID.randomUUID(), new CompanyId(UUID.randomUUID()), new UserId(UUID.randomUUID()), AT);
    }

    @Test
    void 一覧は日本語と英語で招待を示す() throws Exception {
        AccessGrant grant = invited();
        given(queryService.list(any())).willReturn(new ConsigneeInvitationsView.Listing(List.of(grant), List.of()));

        mockMvc.perform(get("/consignee/invitations"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("招待中 / Invited")))
                .andExpect(content().string(containsString("/consignee/invitations/" + grant.id())))
                .andExpect(content().string(not(containsString(TRACKING))));
    }

    @Test
    void 招待がなければ空の知らせを示す() throws Exception {
        given(queryService.list(any())).willReturn(new ConsigneeInvitationsView.Listing(List.of(), List.of()));

        mockMvc.perform(get("/consignee/invitations"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("There are no invitations.")));
    }

    @Test
    void 受諾の前の画面は開示範囲の4項目と受諾の操作を示し予約の情報は示さない() throws Exception {
        AccessGrant grant = invited();
        given(queryService.detail(any(), any()))
                .willReturn(new ConsigneeInvitationsView.Detail(grant, false, Optional.empty()));

        mockMvc.perform(get("/consignee/invitations/" + grant.id()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("到着予定")))
                .andExpect(content().string(containsString("最終更新時刻")))
                .andExpect(content().string(containsString("/acceptance")))
                .andExpect(content().string(containsString("Accept")))
                .andExpect(content().string(not(containsString(TRACKING))));
    }

    @Test
    void 受諾済みの画面は追跡の4項目と追跡番号を示し受諾の操作は示さない() throws Exception {
        AccessGrant grant = invited();
        grant.accept(new UserId(UUID.randomUUID()), AT);
        DisclosedTracking tracking = new DisclosedTracking(
                TRACKING,
                Instant.parse("2026-12-20T00:00:00Z"),
                "輸送中",
                List.of(new DisclosedTracking.DisclosedMilestone("集荷", "JPTYO", Instant.parse("2026-12-01T01:00:00Z"))),
                Optional.of(Instant.parse("2026-12-08T01:00:00Z")),
                false,
                false,
                Optional.empty());
        given(queryService.detail(any(), any()))
                .willReturn(new ConsigneeInvitationsView.Detail(grant, false, Optional.of(tracking)));

        mockMvc.perform(get("/consignee/invitations/" + grant.id()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TRACKING)))
                .andExpect(content().string(containsString("輸送中")))
                .andExpect(content().string(containsString("集荷 JPTYO")))
                .andExpect(content().string(not(containsString("/acceptance"))));
    }

    @Test
    void 期限切れの招待は受諾できない旨を日本語と英語で示す() throws Exception {
        AccessGrant grant = invited();
        given(queryService.detail(any(), any()))
                .willReturn(new ConsigneeInvitationsView.Detail(grant, true, Optional.empty()));

        mockMvc.perform(get("/consignee/invitations/" + grant.id()))
                .andExpect(content().string(containsString("有効期間を過ぎているため、受諾できません。")))
                .andExpect(content().string(containsString("This invitation has expired")))
                .andExpect(content().string(not(containsString("/acceptance"))));
    }

    @Test
    void 受諾したら同じ画面へ戻して結果を示す() throws Exception {
        AccessGrant grant = invited();
        given(acceptanceService.accept(any(), any())).willReturn(new ConsigneeAcceptanceOutcome.Accepted(grant));

        mockMvc.perform(post("/consignee/invitations/" + grant.id() + "/acceptance")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/consignee/invitations/" + grant.id()))
                .andExpect(flash().attributeExists("result"));
    }

    @Test
    void 期限切れの受諾は同じ画面へ戻して理由を示す() throws Exception {
        UUID id = UUID.randomUUID();
        given(acceptanceService.accept(any(), any())).willReturn(new ConsigneeAcceptanceOutcome.Expired());

        mockMvc.perform(post("/consignee/invitations/" + id + "/acceptance").with(csrf()))
                .andExpect(redirectedUrl("/consignee/invitations/" + id))
                .andExpect(flash().attributeExists("problem"));
    }

    @Test
    void 別の企業の許可は404にして試行を残す() throws Exception {
        UUID id = UUID.randomUUID();
        given(queryService.detail(any(), any())).willReturn(new ConsigneeInvitationsView.OutOfScope());
        given(acceptanceService.accept(any(), any())).willReturn(new ConsigneeAcceptanceOutcome.OutOfScope());

        mockMvc.perform(get("/consignee/invitations/" + id)).andExpect(status().isNotFound());
        mockMvc.perform(post("/consignee/invitations/" + id + "/acceptance").with(csrf()))
                .andExpect(status().isNotFound());

        verify(recorder, org.mockito.Mockito.times(2))
                .recordOutOfScope(
                        any(),
                        org.mockito.ArgumentMatchers.eq(ScopedResourceKind.ACCESS_GRANT),
                        org.mockito.ArgumentMatchers.eq(id.toString()));
    }

    @Test
    void 存在しない許可は404() throws Exception {
        given(queryService.detail(any(), any())).willReturn(new ConsigneeInvitationsView.NotFound());
        given(acceptanceService.accept(any(), any())).willReturn(new ConsigneeAcceptanceOutcome.NotFound());

        mockMvc.perform(get("/consignee/invitations/" + UUID.randomUUID())).andExpect(status().isNotFound());
        mockMvc.perform(post("/consignee/invitations/" + UUID.randomUUID() + "/acceptance")
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void 別の企業の許可と存在しない許可は本文まで同じ404で区別できない() throws Exception {
        given(queryService.detail(any(), any()))
                .willReturn(new ConsigneeInvitationsView.OutOfScope(), new ConsigneeInvitationsView.NotFound());

        String otherCompany = mockMvc.perform(get("/consignee/invitations/" + UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String missing = mockMvc.perform(get("/consignee/invitations/" + UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andReturn()
                .getResponse()
                .getContentAsString();

        org.assertj.core.api.Assertions.assertThat(otherCompany).isEqualTo(missing);
    }
}
