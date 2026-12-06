package com.example.cargotracker.identity.interfaces.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeRevocationOutcome;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeRevocationService;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.infrastructure.security.TestActors;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.OutOfScopeAttemptRecorder;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.ScopedResourceKind;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 荷受人の招待の取消し（US-19 AC4。W14 の Bolt 92）。認証・認可はセキュリティの統合テストで確かめる。 */
@WithAuthenticatedActor(Role.SHIPPER)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = ConsigneeRevocationController.class)
@Import(IdentityOutOfScopeResponder.class)
class ConsigneeRevocationControllerTest {

    private static final String TRACKING = "CTABCDEFGH2345";
    private static final UUID GRANT = UUID.fromString("00000000-0000-0000-0000-0000000092aa");
    private static final String PATH =
            "/customer/bookings/" + TRACKING + "/consignee-invitations/" + GRANT + "/revocation";
    private static final String DETAIL = "/customer/bookings/" + TRACKING;

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ConsigneeRevocationService service;

    @MockitoBean
    OutOfScopeAttemptRecorder recorder;

    private static AccessGrant grant() {
        return AccessGrant.invite(
                UUID.randomUUID(),
                new CompanyId(UUID.randomUUID()),
                TestActors.SHIPPER_USER,
                new UtcInstant(Instant.parse("2026-12-07T01:00:00Z")));
    }

    @Test
    void 確認のうえ取り消すと予約の詳細へ戻り結果を示す() throws Exception {
        given(service.revoke(any(), eq(TRACKING), eq(GRANT)))
                .willReturn(new ConsigneeRevocationOutcome.Revoked(grant(), AccessGrantStatus.INVITED));

        mockMvc.perform(post(PATH).param("confirm", "yes").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attributeExists("result"));
    }

    @Test
    void 確認のチェックがなければ取り消さず招待の画面へ戻す() throws Exception {
        mockMvc.perform(post(PATH).with(csrf()))
                .andExpect(redirectedUrl(DETAIL + "/consignee-invitations/new"))
                .andExpect(flash().attributeExists("problem"));

        verify(service, never()).revoke(any(), any(), any());
    }

    @Test
    void すでに閉じた許可は取り消さずその旨を示す() throws Exception {
        given(service.revoke(any(), eq(TRACKING), eq(GRANT)))
                .willReturn(new ConsigneeRevocationOutcome.AlreadyClosed(AccessGrantStatus.REVOKED));

        mockMvc.perform(post(PATH).param("confirm", "yes").with(csrf()))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", "この招待はすでに取消し済みのため、取り消しませんでした。"));
    }

    @Test
    void 他社の予約と他の予約の許可は404にして記録し_ない許可は404で役割のない操作者は403() throws Exception {
        given(service.revoke(any(), eq(TRACKING), eq(GRANT)))
                .willReturn(new ConsigneeRevocationOutcome.OutOfScopeBooking());
        mockMvc.perform(post(PATH).param("confirm", "yes").with(csrf())).andExpect(status().isNotFound());
        verify(recorder).recordOutOfScope(any(), eq(ScopedResourceKind.BOOKING), eq(TRACKING));

        given(service.revoke(any(), eq(TRACKING), eq(GRANT)))
                .willReturn(new ConsigneeRevocationOutcome.OutOfScopeGrant());
        mockMvc.perform(post(PATH).param("confirm", "yes").with(csrf())).andExpect(status().isNotFound());
        verify(recorder).recordOutOfScope(any(), eq(ScopedResourceKind.ACCESS_GRANT), eq(GRANT.toString()));

        given(service.revoke(any(), eq(TRACKING), eq(GRANT))).willReturn(new ConsigneeRevocationOutcome.NotFound());
        mockMvc.perform(post(PATH).param("confirm", "yes").with(csrf())).andExpect(status().isNotFound());

        given(service.revoke(any(), eq(TRACKING), eq(GRANT))).willReturn(new ConsigneeRevocationOutcome.Forbidden());
        mockMvc.perform(post(PATH).param("confirm", "yes").with(csrf())).andExpect(status().isForbidden());
    }
}
