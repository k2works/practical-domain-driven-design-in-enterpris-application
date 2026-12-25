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
import com.example.cargotracker.identity.domain.model.valueobjects.AuditInspection;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditResult;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditTarget;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEvidence;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
            "業務の操作は、見積依頼の承認・差戻し・条件の変更・取下げ、見積りの提示・承認・辞退、経路の確定、本予約の確定と予約の変更・取消しの申請・判断・確定・取りやめ、追跡の実績の登録・採用、訂正の登録・承認・却下、荷受人の招待・受諾・取消しを記録しています。有人案件の対応などはまだ記録していません。記録がないことは、操作がなかったことを意味しません。";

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

    private static final UtcInstant SINCE = new UtcInstant(Instant.parse("2026-11-01T00:00:00Z"));
    private static final Set<String> INSPECTED_TYPES =
            Set.of("TRANSPORT_REQUEST", "QUOTATION", "ROUTING_CASE", "BOOKING", "TRACKING_RECORD");
    private static final AuditInspection NOT_INSPECTED = AuditInspection.notApplicable(SINCE, INSPECTED_TYPES);

    private void inspected(AuditInspection inspection) {
        given(queryService.search(any(), any()))
                .willReturn(new AuditTrailResult.Found(List.of(), 1, false, 200, inspection));
    }

    @Test
    void 欠落は調査が必要の欄に操作と対象と版で示し残りの件数を示す() throws Exception {
        inspected(new AuditInspection(
                SINCE,
                true,
                List.of(new BusinessOperationEvidence(
                        BusinessOperation.ROUTE_CONFIRMED,
                        "RC-2026-0009",
                        1,
                        new UtcInstant(Instant.parse("2026-11-01T01:00:00Z")))),
                3,
                INSPECTED_TYPES));

        assertThat(body(query()))
                .contains("調査が必要（監査記録のない操作 3 件）")
                .contains(">経路の確定</td>")
                .contains(">経路設計案件 RC-2026-0009（経路版 1）</td>")
                .contains("ほかに 2 件あります。期間か対象を絞ってください。")
                .contains(
                        "2026-11-01 09:00 Asia/Tokyo（UTC+09:00）（UTC 2026-11-01 00:00） 以後の見積依頼・見積り・経路設計案件・予約・追跡記録の操作を点検しています")
                .doesNotContain("まだ点検しません");
    }

    @Test
    void 欠落がなければそう示し点検の対象外ならそう示す() throws Exception {
        inspected(new AuditInspection(SINCE, true, List.of(), 0, INSPECTED_TYPES));
        assertThat(body(query())).contains("監査記録のない操作はありません。").doesNotContain("調査が必要（");

        inspected(NOT_INSPECTED);
        assertThat(body(query())).contains("この条件は欠落の点検の対象外です。").doesNotContain("監査記録のない操作はありません。");
    }

    private void found(boolean truncated, AuditTrailEntry... entries) {
        given(queryService.search(any(), any()))
                .willReturn(new AuditTrailResult.Found(List.of(entries), 1, truncated, 200, NOT_INSPECTED));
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
                actorName.map(name -> "A 社"),
                Optional.empty(),
                Map.of());
    }

    @Test
    void 条件を指定するまで照会せず記録の範囲と入力の欄を示す() throws Exception {
        assertThat(body(get(URL)))
                .contains("<h1>監査証跡の照会</h1>")
                .contains(SCOPE_NOTICE)
                .contains("開始日（必須）")
                .contains("終了日（必須。開始日を含めて 31 日まで。対象の種類と ID を指定したときは 366 日まで）")
                .contains(">参照許可</option>")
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
                .contains("前: 営業担当者（SALES）")
                .contains("後: 営業担当者（SALES）・監査担当者（AUDITOR）")
                .contains(SCOPE_NOTICE)
                .doesNotContain("@example.com");
        ArgumentCaptor<AuditTrailQuery> captured = ArgumentCaptor.forClass(AuditTrailQuery.class);
        verify(queryService).search(any(), captured.capture());
        assertThat(captured.getValue())
                .isEqualTo(new AuditTrailQuery(
                        LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-07"), "USER", "u-1", 1));
    }

    @Test
    void 主体と対象のない記録はなしと示し理由を示す() throws Exception {
        found(false, entry(AuditAction.LOGIN_FAILED, Optional.empty(), null, "UNKNOWN_USER"));

        assertThat(body(query()))
                .contains(">ログインの失敗</td>")
                .contains(">登録のない利用者（UNKNOWN_USER）</td>")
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

        given(queryService.search(any(), any()))
                .willReturn(new AuditTrailResult.Found(
                        List.of(entry(AuditAction.LOGOUT, Optional.of("営業 一郎"), null, null)),
                        2,
                        true,
                        200,
                        NOT_INSPECTED));
        assertThat(body(query().param("targetType", "USER").param("page", "2")))
                .contains("2 ページ目（201〜201 件目）")
                .contains("targetType=USER&amp;targetId=&amp;page=1\"")
                .contains(">前の 200 件</a>")
                .contains("targetType=USER&amp;targetId=&amp;page=3\"")
                .contains(">次の 200 件</a>")
                .doesNotContain("条件を絞ってください");
    }

    @Test
    void 一ページだけならページのリンクを出さず二ページ目以後の空は前へ戻れる() throws Exception {
        found(false, entry(AuditAction.LOGOUT, Optional.of("営業 一郎"), null, null));
        assertThat(body(query())).doesNotContain("前の 200 件").doesNotContain("次の 200 件");

        given(queryService.search(any(), any()))
                .willReturn(new AuditTrailResult.Found(List.of(), 3, false, 200, NOT_INSPECTED));
        assertThat(body(query().param("page", "3")))
                .contains("このページに記録はありません。")
                .contains(">前の 200 件</a>")
                .doesNotContain("条件に合う監査記録はありません。");
    }

    @Test
    void 読めないページは照会せず理由を示す() throws Exception {
        assertThat(body(query().param("page", "x"))).contains("ページは 1 以上の数で指定してください");

        verify(queryService, never()).search(any(), any());
    }

    @ParameterizedTest
    @CsvSource({
        "ROUTE_CONFIRMED, ROUTING_CASE, CONFIRMED, 経路版 2, 確定済み（CONFIRMED）",
        "QUOTATION_APPROVED, QUOTATION, APPROVED, 経路版 2, 荷主承認済み（予約待ち）（APPROVED）",
        "QUOTATION_PRESENTED, QUOTATION, PRESENTED, 見積り番号 2, 提示済み（PRESENTED）",
        "BOOKING_CONFIRMED, BOOKING, CONFIRMED, 見積り番号 2, 確定済み（CONFIRMED）",
        "BOOKING_CHANGE_APPROVED, BOOKING, APPROVED, 申請 2, 承認（APPROVED）",
        "MILESTONE_ADOPTED, TRACKING_RECORD, UNDER_REVIEW, 実績 2, 確認中（UNDER_REVIEW）",
        "CORRECTION_APPROVED, TRACKING_RECORD, APPLIED, 訂正 2, 反映済み（APPLIED）",
        "TRANSPORT_REQUEST_APPROVED, TRANSPORT_REQUEST, QUOTING, 版 2, 見積り作成中（QUOTING）",
        "ACCESS_GRANT_REVOKED, ACCESS_GRANT, REVOKED, 版 2, 取消済み（REVOKED）"
    })
    void 版の欄は番号の意味で示し状態は名前とコードで示す(AuditAction action, String type, String after, String version, String state)
            throws Exception {
        found(false, entry(action, Optional.empty(), new AuditTarget(type, "X-1", "2", null, after), null));

        assertThat(body(query())).contains("（" + version + "）</td>").contains("後: " + state);
    }

    @Test
    void 利用者の対象と担当企業は名前で示し知らないコードはそのまま示す() throws Exception {
        found(
                false,
                new AuditTrailEntry(
                        AuditRecord.reconstitute(
                                UUID.randomUUID(),
                                new UtcInstant(Instant.parse("2026-11-01T01:00:00Z")),
                                null,
                                null,
                                AuditAction.ASSIGNMENTS_CHANGED,
                                AuditResult.SUCCESS,
                                "SOMETHING_NEW",
                                new AuditTarget("USER", "u-1", "3", "", "c-1,c-2")),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.of("営業 次郎"),
                        Map.of("c-1", "B 商事")));

        assertThat(body(query()))
                .contains(">利用者 営業 次郎（ID u-1）（版 3）</td>")
                .contains(">SOMETHING_NEW</td>")
                .contains("前: なし")
                .contains("後: B 商事、c-2");
    }

    @ParameterizedTest
    @CsvSource({
        "PERIOD_REVERSED, 終了日は開始日以後にしてください",
        "PERIOD_TOO_LONG, 期間は開始日を含めて 31 日までにしてください（対象の種類と ID を指定したときは 366 日まで）",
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
