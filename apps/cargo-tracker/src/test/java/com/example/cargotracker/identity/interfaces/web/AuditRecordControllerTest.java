package com.example.cargotracker.identity.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailEntry;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailProblem;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQuery;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQueryService;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailResult;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditResult;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditTarget;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** S-21 監査証跡の照会の画面（US-17。Bolt 68。CP-68-3）。 */
@WithAuthenticatedActor(Role.AUDITOR)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = AuditRecordController.class)
class AuditRecordControllerTest {

    private static final String URL = "/staff/audit-records";
    private static final String SCOPE_NOTICE =
            "業務の操作は、見積依頼の承認・差戻し・条件の変更・取下げ、見積りの提示・承認・辞退、経路の確定、本予約の確定と予約の変更・取消しの申請・判断、追跡の実績の登録・採用、訂正の登録・承認・却下を記録しています。有人案件の対応などはまだ記録していません。記録がないことは、操作がなかったことを意味しません。";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AuditTrailQueryService queryService;

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private static MockHttpServletRequestBuilder query() {
        return get(URL).param("from", "2026-11-01").param("to", "2026-11-07");
    }

    private void found(boolean truncated, AuditTrailEntry... entries) {
        given(queryService.search(any(), any()))
                .willReturn(new AuditTrailResult.Found(List.of(entries), truncated, 200));
    }

    private static AuditTrailEntry entry(
            AuditAction action, Optional<String> actorName, AuditTarget target, String reason) {
        return new AuditTrailEntry(
                AuditRecord.reconstitute(
                        UUID.randomUUID(),
                        new UtcInstant(Instant.parse("2026-11-01T01:00:00Z")),
                        actorName.isPresent() ? new UserId(UUID.randomUUID()) : null,
                        actorName.isPresent() ? new CompanyId(UUID.randomUUID()) : null,
                        action,
                        AuditResult.FAILURE,
                        reason,
                        target),
                actorName,
                actorName.map(name -> "A 社"));
    }

    @Test
    void 条件を指定するまで照会せず記録の範囲と入力の欄を示す() throws Exception {
        assertThat(body(get(URL)))
                .contains("<h1>監査証跡の照会</h1>")
                .contains(SCOPE_NOTICE)
                .contains("開始日（必須）")
                .contains("終了日（必須。開始日から 31 日以内）")
                .contains("対象の種類")
                .contains(">見積依頼</option>")
                .contains(">受信記録</option>")
                .contains("対象の ID（対象の種類を選んだとき）")
                .doesNotContain("<table");

        verify(queryService, never()).search(any(), any());
    }

    @Test
    void 条件を照会に渡し時刻と操作と主体と対象と結果と理由と変更前後を示す() throws Exception {
        found(
                false,
                entry(
                        AuditAction.ROLES_CHANGED,
                        Optional.of("管理 花子"),
                        new AuditTarget("USER", "u-1", "3", "SALES", "SALES,AUDITOR"),
                        null));

        String page = body(query().param("targetType", "USER").param("targetId", "u-1"));

        assertThat(page)
                .contains("2026-11-01 10:00 Asia/Tokyo（UTC+09:00）（UTC 2026-11-01 01:00）")
                .contains(">役割の変更</td>")
                .contains(">管理 花子（A 社）</td>")
                .contains(">利用者 u-1（版 3）</td>")
                .contains(">失敗</td>")
                .contains("前: SALES")
                .contains("後: SALES,AUDITOR")
                .contains(SCOPE_NOTICE)
                .doesNotContain("@example.com");
        ArgumentCaptor<AuditTrailQuery> captured = ArgumentCaptor.forClass(AuditTrailQuery.class);
        verify(queryService).search(any(), captured.capture());
        assertThat(captured.getValue())
                .isEqualTo(new AuditTrailQuery(
                        LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-07"), "USER", "u-1"));
    }

    @Test
    void 主体と対象のない記録はなしと示し理由を示す() throws Exception {
        found(false, entry(AuditAction.LOGIN_FAILED, Optional.empty(), null, "UNKNOWN_USER"));

        assertThat(body(query()))
                .contains(">ログインの失敗</td>")
                .contains(">UNKNOWN_USER</td>")
                .containsPattern(">なし</td>\\s*<td[^>]*>なし</td>");
    }

    @ParameterizedTest
    @EnumSource(AuditAction.class)
    void すべての操作に日本語の名前がある(AuditAction action) throws Exception {
        found(false, entry(action, Optional.empty(), null, null));

        assertThat(body(query())).doesNotContain(">" + action.name() + "</td>");
    }

    @Test
    void 該当がなければそう示し上限を超えたら絞り込みを案内する() throws Exception {
        found(false);
        assertThat(body(query()))
                .contains("条件に合う監査記録はありません。")
                .doesNotContain("<table")
                .doesNotContain("条件を絞ってください");

        found(true, entry(AuditAction.LOGOUT, Optional.of("営業 一郎"), null, null));
        assertThat(body(query())).contains("古い方から 200 件だけを示しています。条件を絞ってください。");
    }

    @ParameterizedTest
    @CsvSource({
        "PERIOD_REVERSED, 終了日は開始日以後にしてください",
        "PERIOD_TOO_LONG, 期間は 31 日以内にしてください",
        "TARGET_TYPE_REQUIRED, 対象の ID を指定するときは、対象の種類を選んでください"
    })
    void 条件の誤りは理由を示して入力を残す(AuditTrailProblem problem, String message) throws Exception {
        given(queryService.search(any(), any())).willReturn(new AuditTrailResult.Invalid(problem));

        assertThat(body(query().param("targetId", "TR-2026-0001")))
                .contains(message)
                .contains("value=\"2026-11-01\"")
                .contains("value=\"TR-2026-0001\"");
    }

    @ParameterizedTest
    @CsvSource({"'', 2026-11-07", "2026-11-01, ''", "2026-13-01, 2026-11-07"})
    void 日付がないか読めなければ照会せず理由を示す(String from, String to) throws Exception {
        assertThat(body(get(URL).param("from", from).param("to", to))).contains("開始日と終了日を 2026-11-01 の形で指定してください");

        verify(queryService, never()).search(any(), any());
    }

    @Test
    void 照会が権限なしを返したら403にする() throws Exception {
        given(queryService.search(any(), any())).willReturn(new AuditTrailResult.Forbidden());

        mockMvc.perform(query()).andExpect(status().isForbidden());
    }
}
