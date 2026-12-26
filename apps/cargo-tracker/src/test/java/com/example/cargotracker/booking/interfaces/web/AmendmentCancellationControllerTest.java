package com.example.cargotracker.booking.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.booking.application.internal.commands.CancelAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCancellationCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCancellationOutcome;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentCancellationRefusal;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.OutOfScopeAttemptRecorder;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.ScopedResourceKind;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** S-24 の変更中の予約の取りやめ（US-05 AC4、B-INV-09。Bolt 101-1、D-195）。 */
@WithAuthenticatedActor(Role.SALES)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = AmendmentCancellationController.class)
@Import(BookingOutOfScopeResponder.class)
class AmendmentCancellationControllerTest {

    private static final String TRACKING = "CTABCDEFGH2345";
    private static final String DETAIL = "/staff/bookings/" + TRACKING;
    private static final String CANCELLATION = DETAIL + "/amendment-cancellation";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AmendmentCancellationCommandService commandService;

    @MockitoBean
    OutOfScopeAttemptRecorder recorder;

    @Test
    void 取りやめると期待版を渡して予約の詳細に戻り結果を示す() throws Exception {
        given(commandService.cancel(any())).willReturn(new AmendmentCancellationOutcome.Cancelled());

        mockMvc.perform(post(CANCELLATION).param("expectedVersion", "3").param("confirm", "yes"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", "変更を取りやめ、予約を変更前の合意のまま確定済みに戻しました"));

        ArgumentCaptor<CancelAmendmentCommand> captor = ArgumentCaptor.forClass(CancelAmendmentCommand.class);
        verify(commandService).cancel(captor.capture());
        assertThat(captor.getValue().trackingNumber()).isEqualTo(TRACKING);
        assertThat(captor.getValue().expectedVersion()).isEqualTo(3);
    }

    @Test
    void 変更中でない予約の取りやめは理由を示して予約の詳細に戻る() throws Exception {
        given(commandService.cancel(any()))
                .willReturn(
                        new AmendmentCancellationOutcome.Rejected(AmendmentCancellationRefusal.NOT_UNDER_AMENDMENT));

        mockMvc.perform(post(CANCELLATION).param("expectedVersion", "3").param("confirm", "yes"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", "この予約は変更中ではありません"));
    }

    @Test
    void 古い画面からの取りやめは最新を開き直すよう示す() throws Exception {
        given(commandService.cancel(any())).willReturn(new AmendmentCancellationOutcome.Stale());

        mockMvc.perform(post(CANCELLATION).param("expectedVersion", "2").param("confirm", "yes"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", BookingViews.STALE_NOTICE));
    }

    @Test
    void 予約がなければ404で担当の外も同じ404にして試行を記録する() throws Exception {
        given(commandService.cancel(any())).willReturn(new AmendmentCancellationOutcome.NotFound());
        mockMvc.perform(post(CANCELLATION).param("expectedVersion", "3").param("confirm", "yes"))
                .andExpect(status().isNotFound());

        given(commandService.cancel(any())).willReturn(new AmendmentCancellationOutcome.OutOfScope());
        mockMvc.perform(post(CANCELLATION).param("expectedVersion", "3").param("confirm", "yes"))
                .andExpect(status().isNotFound());

        verify(recorder).recordOutOfScope(any(), eq(ScopedResourceKind.BOOKING), eq(TRACKING));
    }

    @Test
    void 営業担当者でなければ403() throws Exception {
        given(commandService.cancel(any())).willReturn(new AmendmentCancellationOutcome.Forbidden());

        mockMvc.perform(post(CANCELLATION).param("expectedVersion", "3").param("confirm", "yes"))
                .andExpect(status().isForbidden());
    }

    /** 取りやめは取り消せないので、確認のチェックが無い送信は何もせず、予約の詳細に戻して案内する（D-203。Bolt 121-1）。 */
    @Test
    void 確認のチェックが無い取りやめは何もせず確認を求める() throws Exception {
        mockMvc.perform(post(CANCELLATION).param("expectedVersion", "3"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", "取りやめると取り消せないことを確かめて、チェックを入れてください"));

        verifyNoInteractions(commandService);
    }
}
