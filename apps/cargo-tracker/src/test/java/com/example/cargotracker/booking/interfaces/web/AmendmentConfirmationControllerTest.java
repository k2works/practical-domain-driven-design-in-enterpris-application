package com.example.cargotracker.booking.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.booking.application.internal.commands.ConfirmAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentConfirmationOutcome;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentConfirmationRefusal;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.OutOfScopeAttemptRecorder;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.ScopedResourceKind;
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

/** S-24 の変更中の予約を確定済みに戻す操作（US-05 AC4、B-INV-09。Bolt 99-1）。 */
@WithAuthenticatedActor(Role.SALES)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = AmendmentConfirmationController.class)
@Import(BookingOutOfScopeResponder.class)
class AmendmentConfirmationControllerTest {

    private static final String TRACKING = "CTABCDEFGH2345";
    private static final String DETAIL = "/staff/bookings/" + TRACKING;
    private static final String CONFIRMATION = DETAIL + "/amendment-confirmation";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AmendmentCommandService commandService;

    @MockitoBean
    OutOfScopeAttemptRecorder recorder;

    @Test
    void 確定すると期待版を渡して予約の詳細に戻り結果を示す() throws Exception {
        given(commandService.confirmAmendment(any())).willReturn(new AmendmentConfirmationOutcome.Confirmed());

        mockMvc.perform(post(CONFIRMATION).param("expectedVersion", "3"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("result", "変更を確定し、予約を確定済みに戻しました"));

        ArgumentCaptor<ConfirmAmendmentCommand> captor = ArgumentCaptor.forClass(ConfirmAmendmentCommand.class);
        verify(commandService).confirmAmendment(captor.capture());
        assertThat(captor.getValue().trackingNumber()).isEqualTo(TRACKING);
        assertThat(captor.getValue().expectedVersion()).isEqualTo(3);
    }

    @ParameterizedTest
    @CsvSource({
        "NOT_UNDER_AMENDMENT, この予約は変更中ではありません",
        "ROUTE_NOT_RESOLVED, 経路の再設計の確定がまだ届いていないため、確定できません",
        "PRICE_NOT_RESOLVED, 料金の再見積りと荷主の再承認が済んでいないため、確定できません"
    })
    void 確定できない理由を示して予約の詳細に戻る(AmendmentConfirmationRefusal refusal, String message) throws Exception {
        given(commandService.confirmAmendment(any())).willReturn(new AmendmentConfirmationOutcome.Rejected(refusal));

        mockMvc.perform(post(CONFIRMATION).param("expectedVersion", "3"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", message));
    }

    @Test
    void 古い画面からの確定は最新を開き直すよう示す() throws Exception {
        given(commandService.confirmAmendment(any())).willReturn(new AmendmentConfirmationOutcome.Stale());

        mockMvc.perform(post(CONFIRMATION).param("expectedVersion", "2"))
                .andExpect(redirectedUrl(DETAIL))
                .andExpect(flash().attribute("problem", BookingViews.STALE_NOTICE));
    }

    @Test
    void 予約がなければ404で担当の外も同じ404にして試行を記録する() throws Exception {
        given(commandService.confirmAmendment(any())).willReturn(new AmendmentConfirmationOutcome.NotFound());
        mockMvc.perform(post(CONFIRMATION).param("expectedVersion", "3")).andExpect(status().isNotFound());

        given(commandService.confirmAmendment(any())).willReturn(new AmendmentConfirmationOutcome.OutOfScope());
        mockMvc.perform(post(CONFIRMATION).param("expectedVersion", "3")).andExpect(status().isNotFound());

        verify(recorder).recordOutOfScope(any(), eq(ScopedResourceKind.BOOKING), eq(TRACKING));
    }

    @Test
    void 営業担当者でなければ403() throws Exception {
        given(commandService.confirmAmendment(any())).willReturn(new AmendmentConfirmationOutcome.Forbidden());

        mockMvc.perform(post(CONFIRMATION).param("expectedVersion", "3")).andExpect(status().isForbidden());
    }
}
