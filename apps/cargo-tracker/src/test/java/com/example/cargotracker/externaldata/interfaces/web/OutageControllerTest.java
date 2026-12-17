package com.example.cargotracker.externaldata.interfaces.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.externaldata.application.internal.commands.CompleteReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commands.EndOutageCommand;
import com.example.cargotracker.externaldata.application.internal.commands.RegisterManualEntryCommand;
import com.example.cargotracker.externaldata.application.internal.commands.ResolveDiscrepancyCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartOutageCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.Done;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.EntryRefused;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.NotPermitted;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.Refusal;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.Refused;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageService;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationService;
import com.example.cargotracker.externaldata.application.internal.queryservices.OutageDetail;
import com.example.cargotracker.externaldata.application.internal.queryservices.OutageListing;
import com.example.cargotracker.externaldata.application.internal.queryservices.OutageQueryService;
import com.example.cargotracker.externaldata.application.internal.queryservices.OutageSummary;
import com.example.cargotracker.externaldata.application.internal.queryservices.ReconciliationView;
import com.example.cargotracker.externaldata.application.internal.queryservices.StartableSource;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualDifferenceKind;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryRefusal;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ReconciliationStatus;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.Role;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * S-18 連携停止と手動情報（データ責任者。US-15 AC1。Bolt 77、CP-77-4）。画面の見え方（一覧と開始の記録、詳細と手動情報の登録・復旧、PRG と知らせ、誤り、404）
 * だけを見る。認証・認可・CSRF はセキュリティの統合テストが見る。「起きないこと」（サービスを呼ばない）は呼び出しの記録で確かめる。
 */
@WithAuthenticatedActor(Role.DATA_STEWARD)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = OutageController.class)
class OutageControllerTest {

    private static final String LIST_URL = "/staff/external-data/outages";
    private static final UUID SOURCE_ID = UUID.fromString("77000000-0000-0000-0000-000000000001");
    private static final UUID OUTAGE_ID = UUID.fromString("77000000-0000-0000-0000-0000000000aa");
    private static final String DETAIL_URL = LIST_URL + "/" + OUTAGE_ID;
    private static final Instant STARTED = Instant.parse("2026-12-02T01:00:00Z");

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    OutageService outageService;

    @MockitoBean
    OutageQueryService queries;

    @MockitoBean
    ReconciliationService reconciliationService;

    @BeforeEach
    void setUp() {
        given(queries.listing())
                .willReturn(new OutageListing(
                        List.of(new StartableSource(SOURCE_ID, "運送会社A", "MILESTONE")),
                        List.of(new OutageSummary(OUTAGE_ID, "運送会社A", "MILESTONE", STARTED, null))));
        given(queries.detail(OUTAGE_ID))
                .willReturn(java.util.Optional.of(new OutageDetail(
                        OUTAGE_ID,
                        "運送会社A",
                        "MILESTONE",
                        STARTED,
                        null,
                        List.of(new OutageDetail.Entry(
                                ManualEntryTargetType.VOYAGE,
                                "V2026-001",
                                "JPTYO を 12/02 に出港",
                                "運送会社A 担当への電話",
                                STARTED.plusSeconds(600),
                                true)),
                        null)));
    }

    @Test
    void 一覧に停止と開始の記録の欄を示す() throws Exception {
        mockMvc.perform(get(LIST_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("連携停止")))
                .andExpect(content().string(containsString("運送会社A")))
                .andExpect(content().string(containsString("続いている")))
                .andExpect(content().string(containsString("name=\"dataSourceId\"")))
                .andExpect(content().string(containsString("name=\"startedAt\"")));
    }

    @Test
    void 開始を記録すると詳細へPRGで移り知らせを示す() throws Exception {
        given(outageService.start(any(AuthenticatedActor.class), any(StartOutageCommand.class)))
                .willReturn(new Done(OUTAGE_ID));

        mockMvc.perform(post(LIST_URL)
                        .param("dataSourceId", SOURCE_ID.toString())
                        .param("startedAt", "2026-12-02 10:00"))
                .andExpect(redirectedUrl(DETAIL_URL))
                .andExpect(flash().attribute("result", "停止の開始を記録しました。"));

        ArgumentCaptor<StartOutageCommand> command = ArgumentCaptor.forClass(StartOutageCommand.class);
        then(outageService).should().start(any(AuthenticatedActor.class), command.capture());
        org.assertj.core.api.Assertions.assertThat(command.getValue().dataSourceId())
                .isEqualTo(SOURCE_ID);
        // 日本時間 10:00 は UTC 01:00
        org.assertj.core.api.Assertions.assertThat(command.getValue().startedAt())
                .isEqualTo(Instant.parse("2026-12-02T01:00:00Z"));
    }

    @Test
    void 開始の時刻の形が違えばサービスを呼ばずに誤りを示す() throws Exception {
        mockMvc.perform(post(LIST_URL)
                        .param("dataSourceId", SOURCE_ID.toString())
                        .param("startedAt", "12/02 10:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2026-12-02 10:00 の形（日本時間）で入力してください")))
                .andExpect(content().string(containsString("id=\"error-summary\"")));

        then(outageService).should(never()).start(any(), any());
    }

    @Test
    void 情報源を選ばなければサービスを呼ばずに誤りを示す() throws Exception {
        mockMvc.perform(post(LIST_URL).param("startedAt", "2026-12-02 10:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("情報源を 1 つ選んでください")));

        then(outageService).should(never()).start(any(), any());
    }

    @Test
    void 終わっていない停止があれば断る理由と次の行動を示す() throws Exception {
        given(outageService.start(any(AuthenticatedActor.class), any(StartOutageCommand.class)))
                .willReturn(new Refused(Refusal.ALREADY_OPEN));

        mockMvc.perform(post(LIST_URL)
                        .param("dataSourceId", SOURCE_ID.toString())
                        .param("startedAt", "2026-12-02 10:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("終わっていない停止があります")))
                .andExpect(content().string(containsString("先に復旧を記録してください")));
    }

    @Test
    void 開始の時刻が未来なら断る() throws Exception {
        given(outageService.start(any(AuthenticatedActor.class), any(StartOutageCommand.class)))
                .willReturn(new Refused(Refusal.START_IN_FUTURE));

        mockMvc.perform(post(LIST_URL)
                        .param("dataSourceId", SOURCE_ID.toString())
                        .param("startedAt", "2099-12-02 10:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("開始の時刻は今より前にしてください")));
    }

    @Test
    void データ責任者でなければ403() throws Exception {
        given(outageService.start(any(AuthenticatedActor.class), any(StartOutageCommand.class)))
                .willReturn(new NotPermitted());

        mockMvc.perform(post(LIST_URL)
                        .param("dataSourceId", SOURCE_ID.toString())
                        .param("startedAt", "2026-12-02 10:00"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 詳細に手動情報と登録の欄と復旧の欄を示し入力者の名前は出さない() throws Exception {
        mockMvc.perform(get(DETAIL_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("V2026-001")))
                .andExpect(content().string(containsString("JPTYO を 12/02 に出港")))
                .andExpect(content().string(containsString("運送会社A 担当への電話")))
                .andExpect(content().string(containsString("仮")))
                .andExpect(content().string(containsString("name=\"targetKey\"")))
                .andExpect(content().string(containsString("name=\"valueSummary\"")))
                .andExpect(content().string(containsString("name=\"sourceRef\"")))
                .andExpect(content().string(containsString("name=\"endedAt\"")))
                .andExpect(content().string(not(containsString("入力者"))));
    }

    @Test
    void 終わった停止の詳細には登録と復旧の欄を出さない() throws Exception {
        given(queries.detail(OUTAGE_ID))
                .willReturn(java.util.Optional.of(new OutageDetail(
                        OUTAGE_ID, "運送会社A", "MILESTONE", STARTED, STARTED.plusSeconds(3600), List.of(), null)));

        mockMvc.perform(get(DETAIL_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("この停止は終わっています")))
                .andExpect(content().string(not(containsString("name=\"valueSummary\""))))
                .andExpect(content().string(not(containsString("name=\"endedAt\""))));
    }

    @Test
    void ない停止と形の誤ったIDは404() throws Exception {
        given(queries.detail(any())).willReturn(java.util.Optional.empty());

        mockMvc.perform(get(LIST_URL + "/" + UUID.randomUUID())).andExpect(status().isNotFound());
        mockMvc.perform(get(LIST_URL + "/not-a-uuid")).andExpect(status().isNotFound());
    }

    @Test
    void 手動情報を登録すると詳細へPRGで移り仮の状態と知らせる() throws Exception {
        given(outageService.registerManualEntry(any(AuthenticatedActor.class), any(RegisterManualEntryCommand.class)))
                .willReturn(new Done(UUID.randomUUID()));

        mockMvc.perform(post(DETAIL_URL + "/manual-entries")
                        .param("targetType", "VOYAGE")
                        .param("targetKey", "V2026-001")
                        .param("valueSummary", "JPTYO を 12/02 に出港")
                        .param("sourceRef", "電話"))
                .andExpect(redirectedUrl(DETAIL_URL))
                .andExpect(flash().attribute("result", "手動情報を登録しました。仮の状態で残ります。"));
    }

    @Test
    void 出典が空なら欄の誤りで示す() throws Exception {
        given(outageService.registerManualEntry(any(AuthenticatedActor.class), any(RegisterManualEntryCommand.class)))
                .willReturn(new EntryRefused(ManualEntryRefusal.SOURCE_REF_BLANK));

        mockMvc.perform(post(DETAIL_URL + "/manual-entries")
                        .param("targetType", "VOYAGE")
                        .param("targetKey", "V2026-001")
                        .param("valueSummary", "内容")
                        .param("sourceRef", " "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("出典を入力してください")))
                .andExpect(content().string(containsString("id=\"error-summary\"")));
    }

    @Test
    void 対象の種類を選ばなければサービスを呼ばずに誤りを示す() throws Exception {
        mockMvc.perform(post(DETAIL_URL + "/manual-entries")
                        .param("targetKey", "V2026-001")
                        .param("valueSummary", "内容")
                        .param("sourceRef", "電話"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("対象の種類を選んでください")));

        then(outageService).should(never()).registerManualEntry(any(), any());
    }

    @Test
    void 復旧を記録すると詳細へPRGで移り知らせる() throws Exception {
        given(outageService.end(any(AuthenticatedActor.class), any(EndOutageCommand.class)))
                .willReturn(new Done(OUTAGE_ID));

        mockMvc.perform(post(DETAIL_URL + "/end").param("endedAt", "2026-12-02 11:00"))
                .andExpect(redirectedUrl(DETAIL_URL))
                .andExpect(flash().attribute("result", "復旧を記録しました。"));
    }

    @Test
    void 復旧の時刻が開始以前なら断る() throws Exception {
        OutageOutcome refused = new Refused(Refusal.END_NOT_AFTER_START);
        given(outageService.end(any(AuthenticatedActor.class), any(EndOutageCommand.class)))
                .willReturn(refused);

        mockMvc.perform(post(DETAIL_URL + "/end").param("endedAt", "2026-12-02 09:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("復旧の時刻は開始より後にしてください")));
    }

    // --- 復旧照合（Bolt 78、US-15 AC3、CP-78-4） ---

    private static final Instant ENDED = STARTED.plusSeconds(3600);

    private static ReconciliationView view(int expected, int received) {
        return new ReconciliationView(
                UUID.randomUUID(),
                ReconciliationStatus.IN_PROGRESS,
                expected,
                received,
                2,
                1,
                0,
                0,
                1,
                STARTED.plusSeconds(7200),
                List.of(new ReconciliationView.Difference(
                        1, ManualDifferenceKind.VALUE_DIFFERS, "手動情報（V1）の内容が原本と違います。")),
                null);
    }

    private void endedDetail(ReconciliationView reconciliation) {
        given(queries.detail(OUTAGE_ID))
                .willReturn(java.util.Optional.of(
                        new OutageDetail(OUTAGE_ID, "運送会社A", "VOYAGE", STARTED, ENDED, List.of(), reconciliation)));
    }

    @Test
    void 終わった停止の詳細に復旧照合を始める欄を出す() throws Exception {
        endedDetail(null);

        mockMvc.perform(get(DETAIL_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("復旧照合")))
                .andExpect(content().string(containsString("name=\"expectedCount\"")))
                .andExpect(content().string(containsString("復旧照合を始める")));
    }

    @Test
    void 続いている停止の詳細には復旧照合の欄を出さない() throws Exception {
        mockMvc.perform(get(DETAIL_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("name=\"expectedCount\""))))
                .andExpect(content().string(not(containsString("復旧照合を始める"))));
    }

    @Test
    void 復旧照合の結果に分類別の件数と受信件数と差異を示し件数が合えば一致の注意を出さない() throws Exception {
        endedDetail(view(4, 4));

        mockMvc.perform(get(DETAIL_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("照合中")))
                .andExpect(content().string(containsString("手動情報（V1）の内容が原本と違います。")))
                .andExpect(content().string(containsString("内容の違い")))
                .andExpect(content().string(not(containsString("件数が一致しません"))));
    }

    @Test
    void 受信件数と期待する件数が違えば件数が一致しませんと示す() throws Exception {
        endedDetail(view(9, 4));

        mockMvc.perform(get(DETAIL_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("件数が一致しません")));
    }

    @Test
    void 復旧照合を始めると詳細へPRGで移り知らせる() throws Exception {
        given(reconciliationService.start(any(AuthenticatedActor.class), any(StartReconciliationCommand.class)))
                .willReturn(new ReconciliationOutcome.Done(UUID.randomUUID()));

        mockMvc.perform(post(DETAIL_URL + "/reconciliation").param("expectedCount", "12"))
                .andExpect(redirectedUrl(DETAIL_URL))
                .andExpect(flash().attribute("result", "復旧照合を始めました。"));

        ArgumentCaptor<StartReconciliationCommand> captor = ArgumentCaptor.forClass(StartReconciliationCommand.class);
        then(reconciliationService).should().start(any(AuthenticatedActor.class), captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue())
                .isEqualTo(new StartReconciliationCommand(OUTAGE_ID, 12));
    }

    @Test
    void 期待する件数が整数でなければサービスを呼ばずに断る() throws Exception {
        endedDetail(null);

        for (String bad : List.of("", "  ", "abc", "-1", "1.5")) {
            mockMvc.perform(post(DETAIL_URL + "/reconciliation").param("expectedCount", bad))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("0 以上の整数で入力してください")));
        }

        then(reconciliationService).should(never()).start(any(), any());
    }

    @Test
    void 続いている停止の復旧照合は断る() throws Exception {
        endedDetail(null);
        given(reconciliationService.start(any(AuthenticatedActor.class), any(StartReconciliationCommand.class)))
                .willReturn(new ReconciliationOutcome.Refused(ReconciliationOutcome.Refusal.OUTAGE_OPEN));

        mockMvc.perform(post(DETAIL_URL + "/reconciliation").param("expectedCount", "3"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("復旧を記録していない停止には、照合を始められません")));
    }

    @Test
    void 完了した復旧照合は作り直せないと示す() throws Exception {
        endedDetail(null);
        given(reconciliationService.start(any(AuthenticatedActor.class), any(StartReconciliationCommand.class)))
                .willReturn(new ReconciliationOutcome.Refused(ReconciliationOutcome.Refusal.ALREADY_COMPLETED));

        mockMvc.perform(post(DETAIL_URL + "/reconciliation").param("expectedCount", "3"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("この停止の復旧照合はすでに完了しています")));
    }

    @Test
    void データ責任者でなければ復旧照合は403() throws Exception {
        given(reconciliationService.start(any(AuthenticatedActor.class), any(StartReconciliationCommand.class)))
                .willReturn(new ReconciliationOutcome.NotPermitted());

        mockMvc.perform(post(DETAIL_URL + "/reconciliation").param("expectedCount", "3"))
                .andExpect(status().isForbidden());
    }

    // --- 差異の確認と完了（Bolt 79、US-15 AC4、CP-79-3） ---

    private static ReconciliationView view(ReconciliationStatus status, boolean resolved, int expected, int received) {
        Instant at = ENDED.plusSeconds(9000);
        return new ReconciliationView(
                UUID.randomUUID(),
                status,
                expected,
                received,
                1,
                0,
                0,
                0,
                0,
                ENDED.plusSeconds(7200),
                List.of(new ReconciliationView.Difference(
                        1,
                        ManualDifferenceKind.NO_ORIGINAL,
                        "手動情報（V1）に対応する採用の原本がありません。",
                        resolved ? "電話で確認した" : null,
                        resolved ? at : null)),
                status == ReconciliationStatus.COMPLETED ? at : null);
    }

    @Test
    void 照合中の詳細に未対応の差異の対応の欄と完了のボタンを出す() throws Exception {
        endedDetail(view(ReconciliationStatus.IN_PROGRESS, false, 1, 1));

        mockMvc.perform(get(DETAIL_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"resolution\"")))
                .andExpect(content().string(containsString("対応を記録する")))
                .andExpect(content().string(containsString("復旧照合を完了する")))
                .andExpect(content().string(containsString("復旧照合を作り直す")));
    }

    @Test
    void 対応を記録した差異は内容を示し作り直しの欄を出さない() throws Exception {
        endedDetail(view(ReconciliationStatus.IN_PROGRESS, true, 1, 1));

        mockMvc.perform(get(DETAIL_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("電話で確認した")))
                .andExpect(content().string(not(containsString("name=\"resolution\""))))
                .andExpect(content().string(not(containsString("復旧照合を作り直す"))))
                .andExpect(content().string(containsString("作り直せません")));
    }

    @Test
    void 完了した照合は完了と示し操作の欄を出さない() throws Exception {
        endedDetail(view(ReconciliationStatus.COMPLETED, true, 1, 1));

        mockMvc.perform(get(DETAIL_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("完了した時刻")))
                .andExpect(content().string(not(containsString("復旧照合を完了する"))))
                .andExpect(content().string(not(containsString("name=\"resolution\""))))
                .andExpect(content().string(not(containsString("name=\"expectedCount\""))));
    }

    @Test
    void 差異に対応を記録すると詳細へPRGで移り知らせる() throws Exception {
        given(reconciliationService.resolve(any(AuthenticatedActor.class), any(ResolveDiscrepancyCommand.class)))
                .willReturn(new ReconciliationOutcome.Done(UUID.randomUUID()));

        mockMvc.perform(post(DETAIL_URL + "/reconciliation/discrepancies/1/resolution")
                        .param("resolution", "電話で確認した"))
                .andExpect(redirectedUrl(DETAIL_URL))
                .andExpect(flash().attribute("result", "対応を記録しました。"));

        ArgumentCaptor<ResolveDiscrepancyCommand> captor = ArgumentCaptor.forClass(ResolveDiscrepancyCommand.class);
        then(reconciliationService).should().resolve(any(AuthenticatedActor.class), captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue())
                .isEqualTo(new ResolveDiscrepancyCommand(OUTAGE_ID, 1, "電話で確認した"));
    }

    @Test
    void 対応の記録が空なら断りをエラー要約に示す() throws Exception {
        endedDetail(view(ReconciliationStatus.IN_PROGRESS, false, 1, 1));
        given(reconciliationService.resolve(any(AuthenticatedActor.class), any(ResolveDiscrepancyCommand.class)))
                .willReturn(new ReconciliationOutcome.Refused(ReconciliationOutcome.Refusal.RESOLUTION_BLANK));

        mockMvc.perform(post(DETAIL_URL + "/reconciliation/discrepancies/1/resolution")
                        .param("resolution", " "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"error-summary\"")))
                .andExpect(content().string(containsString("対応の記録を入力してください")));
    }

    @Test
    void 差異の番号が整数でなければ404でサービスを呼ばない() throws Exception {
        mockMvc.perform(post(DETAIL_URL + "/reconciliation/discrepancies/x/resolution")
                        .param("resolution", "対応"))
                .andExpect(status().isNotFound());

        then(reconciliationService).should(never()).resolve(any(), any());
    }

    @Test
    void 復旧照合を完了すると詳細へPRGで移り知らせる() throws Exception {
        given(reconciliationService.complete(any(AuthenticatedActor.class), any(CompleteReconciliationCommand.class)))
                .willReturn(new ReconciliationOutcome.Done(UUID.randomUUID()));

        mockMvc.perform(post(DETAIL_URL + "/reconciliation/completion"))
                .andExpect(redirectedUrl(DETAIL_URL))
                .andExpect(flash().attribute("result", "復旧照合を完了しました。"));
    }

    @Test
    void 完了の断りの理由をエラー要約に示す() throws Exception {
        endedDetail(view(ReconciliationStatus.IN_PROGRESS, false, 9, 1));
        given(reconciliationService.complete(any(AuthenticatedActor.class), any(CompleteReconciliationCommand.class)))
                .willReturn(new ReconciliationOutcome.Refused(ReconciliationOutcome.Refusal.COUNTS_MISMATCH));

        mockMvc.perform(post(DETAIL_URL + "/reconciliation/completion"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"error-summary\"")))
                .andExpect(content().string(containsString("受信件数と期待する件数が一致しないため、完了できません")));
    }

    @Test
    void データ責任者でなければ差異の対応と完了は403() throws Exception {
        given(reconciliationService.resolve(any(AuthenticatedActor.class), any(ResolveDiscrepancyCommand.class)))
                .willReturn(new ReconciliationOutcome.NotPermitted());
        given(reconciliationService.complete(any(AuthenticatedActor.class), any(CompleteReconciliationCommand.class)))
                .willReturn(new ReconciliationOutcome.NotPermitted());

        mockMvc.perform(post(DETAIL_URL + "/reconciliation/discrepancies/1/resolution")
                        .param("resolution", "対応"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(DETAIL_URL + "/reconciliation/completion")).andExpect(status().isForbidden());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(ReconciliationOutcome.Refusal.class)
    void 復旧照合の断りの理由にはすべて文言がある(ReconciliationOutcome.Refusal reason) throws Exception {
        endedDetail(view(ReconciliationStatus.IN_PROGRESS, false, 1, 1));
        given(reconciliationService.complete(any(AuthenticatedActor.class), any(CompleteReconciliationCommand.class)))
                .willReturn(new ReconciliationOutcome.Refused(reason));

        mockMvc.perform(post(DETAIL_URL + "/reconciliation/completion"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(">null<"))));
    }
}
