package com.example.cargotracker.identity.interfaces.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeInvitationOutcome;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeInvitationService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationPage;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationQueryService;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.infrastructure.security.TestActors;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.OutOfScopeAttemptRecorder;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.ScopedResourceKind;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** C-07 から開く荷受人の招待（US-19 AC1・AC3・AC5・AC6。W14 の Bolt 90）。認証・認可はセキュリティの統合テストで確かめる。 */
@WithAuthenticatedActor(Role.SHIPPER)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = ConsigneeInvitationController.class)
@Import(IdentityOutOfScopeResponder.class)
class ConsigneeInvitationControllerTest {

    private static final String TRACKING = "CTABCDEFGH2345";
    private static final String PATH = "/customer/bookings/" + TRACKING + "/consignee-invitations/new";
    private static final UUID CONSIGNEE = UUID.fromString("00000000-0000-0000-0000-00000000c002");
    private static final UtcInstant AT = new UtcInstant(Instant.parse("2026-12-07T01:00:00Z"));

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ConsigneeInvitationService commandService;

    @MockitoBean
    OutOfScopeAttemptRecorder recorder;

    @MockitoBean
    ConsigneeInvitationQueryService queryService;

    private static AccessGrant grant() {
        return AccessGrant.invite(UUID.randomUUID(), new CompanyId(CONSIGNEE), TestActors.SHIPPER_USER, AT);
    }

    private void pageIs(Optional<AccessGrant> existing) {
        given(queryService.page(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(TRACKING)))
                .willReturn(new ConsigneeInvitationPage.Found(TRACKING, CONSIGNEE, "荷受人株式会社", existing));
    }

    @Test
    void 画面は荷受人の企業と開示項目と有効期間を示し招待のボタンを出す() throws Exception {
        pageIs(Optional.empty());

        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("荷受人株式会社")))
                .andExpect(content().string(containsString("<li>到着予定</li>")))
                .andExpect(content().string(containsString("<li>現在状態</li>")))
                .andExpect(content().string(containsString("<li>主要実績</li>")))
                .andExpect(content().string(containsString("<li>最終更新時刻</li>")))
                .andExpect(content().string(containsString("招待の日から 14 日間")))
                .andExpect(content().string(containsString("料金・契約条件・書類・ほかの予約は示しません。")))
                .andExpect(content().string(containsString("荷受人を招待する")))
                .andExpect(content().string(containsString("name=\"consigneeCompanyId\"")));
    }

    @Test
    void すでに招待があれば既存の状態を示し招待のボタンを出さない() throws Exception {
        pageIs(Optional.of(grant()));

        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("招待中（受諾待ち）")))
                .andExpect(content().string(not(containsString("荷受人を招待する</button>"))));
    }

    @Test
    void 他社の予約と存在しない予約は404にし役割のない操作者は403にする() throws Exception {
        given(queryService.page(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(TRACKING)))
                .willReturn(new ConsigneeInvitationPage.OutOfScope());
        mockMvc.perform(get(PATH)).andExpect(status().isNotFound());
        // 他社の予約の試行は担当範囲の外の試行として監査記録に残す（CP-90-4）
        verify(recorder)
                .recordOutOfScope(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(ScopedResourceKind.BOOKING),
                        org.mockito.ArgumentMatchers.eq(TRACKING));

        given(queryService.page(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(TRACKING)))
                .willReturn(new ConsigneeInvitationPage.NotFound());
        mockMvc.perform(get(PATH)).andExpect(status().isNotFound());

        given(queryService.page(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(TRACKING)))
                .willReturn(new ConsigneeInvitationPage.Forbidden());
        mockMvc.perform(get(PATH)).andExpect(status().isForbidden());
    }

    @Test
    void 招待を発行すると予約の詳細へ戻り有効期限を結果に示す() throws Exception {
        given(commandService.invite(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(TRACKING),
                        org.mockito.ArgumentMatchers.eq(CONSIGNEE)))
                .willReturn(new ConsigneeInvitationOutcome.Invited(grant(), 0));

        mockMvc.perform(post(PATH).with(csrf()).param("consigneeCompanyId", CONSIGNEE.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/customer/bookings/" + TRACKING))
                .andExpect(flash().attribute("result", containsString("荷受人を招待しました。受諾の期限は 2026-12-21")))
                .andExpect(flash().attribute("result", containsString("招待のメールを荷受人の企業の利用者へ送りました")));
    }

    @Test
    void 招待メールを送れなかった宛先があれば発行は残して結果に示す() throws Exception {
        given(commandService.invite(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(TRACKING),
                        org.mockito.ArgumentMatchers.eq(CONSIGNEE)))
                .willReturn(new ConsigneeInvitationOutcome.Invited(grant(), 2));

        mockMvc.perform(post(PATH).with(csrf()).param("consigneeCompanyId", CONSIGNEE.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("result", containsString("荷受人を招待しました")))
                .andExpect(flash().attribute("result", containsString("2 件の宛先にはメールを送れませんでした")));
    }

    @Test
    void 利用者が未登録なら発行せずシステム管理者への依頼を示す() throws Exception {
        pageIs(Optional.empty());
        given(commandService.invite(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(TRACKING),
                        org.mockito.ArgumentMatchers.eq(CONSIGNEE)))
                .willReturn(new ConsigneeInvitationOutcome.NoRegisteredUser());

        mockMvc.perform(post(PATH).with(csrf()).param("consigneeCompanyId", CONSIGNEE.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("システム管理者に、荷受人の企業の利用者の登録を依頼してください。")));
    }

    @Test
    void 荷受人でない指定先は発行せず理由だけを示し予約の情報を出さない() throws Exception {
        pageIs(Optional.empty());
        given(commandService.invite(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(TRACKING),
                        org.mockito.ArgumentMatchers.any()))
                .willReturn(new ConsigneeInvitationOutcome.NotConsignee());

        mockMvc.perform(post(PATH)
                        .with(csrf())
                        .param("consigneeCompanyId", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("この予約の荷受人ではないため、招待を発行できません。")));
    }

    @Test
    void すでに招待があれば重ねて発行せず既存の状態を示す() throws Exception {
        pageIs(Optional.of(grant()));
        given(commandService.invite(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(TRACKING),
                        org.mockito.ArgumentMatchers.eq(CONSIGNEE)))
                .willReturn(new ConsigneeInvitationOutcome.AlreadyInvited(grant()));

        mockMvc.perform(post(PATH).with(csrf()).param("consigneeCompanyId", CONSIGNEE.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("重ねて発行しませんでした。")));
    }

    @Test
    void 指定先が読めない値でも荷受人でない扱いで発行しない() throws Exception {
        pageIs(Optional.empty());
        given(commandService.invite(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(TRACKING),
                        org.mockito.ArgumentMatchers.isNull()))
                .willReturn(new ConsigneeInvitationOutcome.NotConsignee());

        mockMvc.perform(post(PATH).with(csrf()).param("consigneeCompanyId", "壊れた値"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("荷受人ではないため、招待を発行できません。")));
    }

    @Test
    void 他社の予約への発行は404にする() throws Exception {
        given(commandService.invite(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(TRACKING),
                        org.mockito.ArgumentMatchers.any()))
                .willReturn(new ConsigneeInvitationOutcome.OutOfScope());

        mockMvc.perform(post(PATH).with(csrf()).param("consigneeCompanyId", CONSIGNEE.toString()))
                .andExpect(status().isNotFound());
        verify(recorder)
                .recordOutOfScope(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(ScopedResourceKind.BOOKING),
                        org.mockito.ArgumentMatchers.eq(TRACKING));
    }
}
