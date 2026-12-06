package com.example.cargotracker.identity.interfaces.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryResult;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryResult.Attempt;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryService;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.OutOfScopeAttemptRecorder;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.ScopedResourceKind;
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

/** 荷受人の追跡の照会（C-11。US-10 AC1〜AC6。W14 の Bolt 93）。認証・認可はセキュリティの統合テストで確かめる。 */
@WithAuthenticatedActor(Role.CONSIGNEE)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = ConsigneeTrackingController.class)
@Import(IdentityOutOfScopeResponder.class)
class ConsigneeTrackingControllerTest {

    private static final String NUMBER = "CTABCDEFGH2345";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ConsigneeTrackingInquiryService inquiryService;

    @MockitoBean
    OutOfScopeAttemptRecorder recorder;

    private static DisclosedTracking disclosed(boolean underReview, boolean stale) {
        return new DisclosedTracking(
                NUMBER,
                Instant.parse("2026-12-20T00:00:00Z"),
                underReview ? "確認中" : "輸送中",
                List.of(new DisclosedTracking.DisclosedMilestone("集荷", "JPTYO", Instant.parse("2026-12-01T01:00:00Z"))),
                Optional.of(Instant.parse("2026-12-08T01:00:00Z")),
                underReview,
                stale,
                Optional.of(Instant.parse("2026-12-10T01:00:00Z")));
    }

    @Test
    void 追跡番号を入れる前は入力欄だけを日本語と英語で示し照会しない() throws Exception {
        mockMvc.perform(get("/consignee/tracking"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("追跡の照会")))
                .andExpect(content().string(containsString("Track a shipment")))
                .andExpect(content().string(containsString("name=\"trackingNumber\"")))
                .andExpect(content().string(not(containsString("tracking-unavailable"))));
        verify(inquiryService, never()).inquire(any(), any());
    }

    @Test
    void 開示された追跡は4項目と追跡番号を日本語と英語で示し案内は出さない() throws Exception {
        given(inquiryService.inquire(any(), eq(NUMBER)))
                .willReturn(new ConsigneeTrackingInquiryResult.Disclosed(disclosed(false, false)));

        mockMvc.perform(get("/consignee/tracking").param("trackingNumber", NUMBER))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(NUMBER)))
                .andExpect(content().string(containsString("到着予定")))
                .andExpect(content().string(containsString("Estimated arrival")))
                .andExpect(content().string(containsString("輸送中")))
                .andExpect(content().string(containsString("集荷 JPTYO")))
                .andExpect(content().string(containsString("最終更新時刻")))
                .andExpect(content().string(not(containsString("under-review-notice"))))
                .andExpect(content().string(not(containsString("stale-notice"))));
        verify(recorder, never()).recordOutOfScope(any(), any(), any());
    }

    @Test
    void 確認中の案内は判明していること_未確定のこと_次の行動_次回の更新_担当窓口を日本語と英語で示す() throws Exception {
        given(inquiryService.inquire(any(), eq(NUMBER)))
                .willReturn(new ConsigneeTrackingInquiryResult.Disclosed(disclosed(true, false)));

        mockMvc.perform(get("/consignee/tracking").param("trackingNumber", NUMBER))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("under-review-notice")))
                .andExpect(content().string(containsString("判明していること")))
                .andExpect(content().string(containsString("What is known")))
                .andExpect(content().string(containsString("未確定のこと")))
                .andExpect(content().string(containsString("Not yet confirmed")))
                .andExpect(content().string(containsString("次の行動")))
                .andExpect(content().string(containsString("Next action")))
                .andExpect(content().string(containsString("次回の更新")))
                .andExpect(content().string(containsString("Next update")))
                .andExpect(content().string(containsString("2026-12-10")))
                .andExpect(content().string(containsString("担当窓口")))
                .andExpect(content().string(containsString("Contact")))
                .andExpect(content().string(containsString("09:00")))
                .andExpect(content().string(not(containsString("stale-notice"))));
    }

    @Test
    void 鮮度超過の案内を示す() throws Exception {
        given(inquiryService.inquire(any(), eq(NUMBER)))
                .willReturn(new ConsigneeTrackingInquiryResult.Disclosed(disclosed(false, true)));

        mockMvc.perform(get("/consignee/tracking").param("trackingNumber", NUMBER))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("stale-notice")))
                .andExpect(content().string(containsString("最新とは限らず")))
                .andExpect(content().string(containsString("may not be the latest")))
                .andExpect(content().string(not(containsString("under-review-notice"))));
    }

    @Test
    void 追跡が未開始なら未開始と示す() throws Exception {
        given(inquiryService.inquire(any(), eq(NUMBER)))
                .willReturn(new ConsigneeTrackingInquiryResult.NotStarted(NUMBER));

        mockMvc.perform(get("/consignee/tracking").param("trackingNumber", NUMBER))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("追跡はまだ始まっていません")))
                .andExpect(content().string(containsString("Tracking has not started yet")));
    }

    @Test
    void 照会できないときは理由を示さず同じ文を示す_予約と取り消された許可は記録し存在しない追跡番号は記録しない() throws Exception {
        UUID grantId = UUID.randomUUID();
        given(inquiryService.inquire(any(), eq("CTAAAAAAAAAAAB")))
                .willReturn(new ConsigneeTrackingInquiryResult.Unavailable(new Attempt.OnBooking("CTAAAAAAAAAAAB")));
        given(inquiryService.inquire(any(), eq("CTBBBBBBBBBBBB")))
                .willReturn(new ConsigneeTrackingInquiryResult.Unavailable(new Attempt.OnRevokedGrant(grantId)));
        given(inquiryService.inquire(any(), eq("CTZZZZZZZZ9999")))
                .willReturn(new ConsigneeTrackingInquiryResult.Unavailable(new Attempt.NotRecorded()));

        String first = body("CTAAAAAAAAAAAB");
        String second = body("CTBBBBBBBBBBBB");
        String third = body("CTZZZZZZZZ9999");

        // 追跡番号の入力欄の値を除いて、応答は同じ（予約があるかを知らせない。BR-07）
        org.assertj.core.api.Assertions.assertThat(strip(first, "CTAAAAAAAAAAAB"))
                .isEqualTo(strip(second, "CTBBBBBBBBBBBB"))
                .isEqualTo(strip(third, "CTZZZZZZZZ9999"))
                .contains("tracking-unavailable")
                .contains("This tracking number cannot be viewed");
        verify(recorder).recordOutOfScope(any(), eq(ScopedResourceKind.BOOKING), eq("CTAAAAAAAAAAAB"));
        verify(recorder).recordOutOfScope(any(), eq(ScopedResourceKind.ACCESS_GRANT), eq(grantId.toString()));
        verify(recorder, org.mockito.Mockito.times(2)).recordOutOfScope(any(), any(), any());
    }

    @Test
    void 荷受人の役割でなければ403() throws Exception {
        given(inquiryService.inquire(any(), any())).willReturn(new ConsigneeTrackingInquiryResult.Forbidden());

        mockMvc.perform(get("/consignee/tracking").param("trackingNumber", NUMBER))
                .andExpect(status().isForbidden());
    }

    private String body(String number) throws Exception {
        return mockMvc.perform(get("/consignee/tracking").param("trackingNumber", number))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private static String strip(String html, String number) {
        return html.replace(number, "N");
    }
}
