package com.example.cargotracker.quotation.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.example.cargotracker.identity.infrastructure.security.TestActors;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.quotation.application.internal.commands.ResubmitTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.ReviseTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.SubmitTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.WithdrawTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commandservices.ResubmissionOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.RevisionOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.SubmissionOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.TransportRequestCommandService;
import com.example.cargotracker.quotation.application.internal.commandservices.WithdrawalOutcome;
import com.example.cargotracker.quotation.application.internal.queryservices.DocumentFile;
import com.example.cargotracker.quotation.application.internal.queryservices.DocumentOpening;
import com.example.cargotracker.quotation.application.internal.queryservices.QuotationQueryService;
import com.example.cargotracker.quotation.application.internal.queryservices.TransportRequestPage;
import com.example.cargotracker.quotation.application.internal.queryservices.TransportRequestQueryService;
import com.example.cargotracker.quotation.domain.model.aggregates.ConcurrentTransportRequestUpdateException;
import com.example.cargotracker.quotation.domain.model.aggregates.Quotation;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRoute;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRouteLeg;
import com.example.cargotracker.quotation.domain.model.valueobjects.CargoCategory;
import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentMediaType;
import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentScanStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentType;
import com.example.cargotracker.quotation.domain.model.valueobjects.PackageType;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationInput;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.RequiredDocument;
import com.example.cargotracker.quotation.domain.model.valueobjects.RequiredDocumentAttachment;
import com.example.cargotracker.quotation.domain.model.valueobjects.ResubmissionRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.RevisionRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsInput;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipperLatestQuotationSummary;
import com.example.cargotracker.quotation.domain.model.valueobjects.SubmissionViolations;
import com.example.cargotracker.quotation.domain.model.valueobjects.SubmissionViolations.Item;
import com.example.cargotracker.quotation.domain.model.valueobjects.SubmissionViolations.Reason;
import com.example.cargotracker.quotation.domain.model.valueobjects.SubmissionViolations.Violation;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestSummary;
import com.example.cargotracker.quotation.domain.model.valueobjects.WithdrawalRejection;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

// 画面の単体テストはコントローラーの振る舞いだけを見る。認証・認可・CSRF はセキュリティの統合テストで確かめる（Bolt 14）
@WithAuthenticatedActor(Role.SHIPPER)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = TransportRequestController.class,
        properties = {
            "cargotracker.provisional-consignees.companies[0].id=00000000-0000-0000-0000-000000000201",
            "cargotracker.provisional-consignees.companies[0].name=荷受人 A（仮）",
            "cargotracker.provisional-consignees.companies[1].id=00000000-0000-0000-0000-000000000202",
            "cargotracker.provisional-consignees.companies[1].name=荷受人 B（仮）"
        })
class TransportRequestControllerTest {

    private static final CompanyId SHIPPER = TestActors.SHIPPER_COMPANY;
    private static final UserId USER = TestActors.SHIPPER_USER;
    private static final UserId STAFF = TestActors.STAFF_USER;
    private static final TransportRequestId ID =
            new TransportRequestId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
    private static final TransportRequestNumber NUMBER = new TransportRequestNumber(2026, 1);
    private static final SubmissionOutcome SUBMITTED = new SubmissionOutcome.Submitted(ID, NUMBER);

    /** 画面の必須条件をそろえた入力から作られる、輸送条件の入力。希望到着期限は日本時間の 09:00（UTC 00:00）。 */
    private static final ShipmentTermsInput COMPLETE_INPUT = new ShipmentTermsInput(
            ShipmentTermsFixture.CONSIGNEE,
            new Location("JPTYO"),
            new Location("NLRTM"),
            new UtcInstant(Instant.parse("2026-11-02T00:00:00Z")),
            CargoCategory.GENERAL,
            PackageType.PALLET,
            12,
            new BigDecimal("8400"),
            new BigDecimal("32.5"));

    /** 見積りの失効の表示を決める固定の時計（見本の有効期限 2099-10-08T09:00:00Z より前）。 */
    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ProvisionalConsigneeProperties.class)
    static class Properties {

        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-10-06T01:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TransportRequestCommandService commandService;

    @MockitoBean
    TransportRequestQueryService queryService;

    @MockitoBean
    QuotationQueryService quotationQueryService;

    /** 必須条件をそろえた画面の入力。{@code overrides} は「項目名, 値」の組で、その項目の値を置き換える。 */
    private static MockHttpServletRequestBuilder completeForm(String... overrides) {
        return completeForm(post("/customer/transport-requests"), overrides);
    }

    /** 必須条件をそろえた画面の入力を、指定の送り先に送る。 */
    private static <B extends AbstractMockHttpServletRequestBuilder<B>> B completeForm(B request, String... overrides) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("consignee", "00000000-0000-0000-0000-000000000201");
        values.put("origin", "JPTYO");
        values.put("destination", "NLRTM");
        values.put("arrivalDeadline", "2026-11-02 09:00");
        values.put("cargoCategory", "GENERAL");
        values.put("packageType", "PALLET");
        values.put("packageCount", "12");
        values.put("grossWeightKg", "8400");
        values.put("volumeM3", "32.5");
        for (int i = 0; i < overrides.length; i += 2) {
            values.put(overrides[i], overrides[i + 1]);
        }
        values.forEach(request::param);
        return request;
    }

    @Test
    void 見積依頼の作成画面に必須条件の入力欄と仮の荷受人の一覧を表示する() throws Exception {
        mockMvc.perform(get("/customer/transport-requests/new"))
                .andExpect(status().isOk())
                .andExpect(view().name("quotation/transport-requests/new"))
                .andExpect(content().string(containsString("荷受人")))
                .andExpect(content().string(containsString("荷受人 A（仮）")))
                .andExpect(content().string(containsString("出発地（UN/LOCODE）")))
                .andExpect(content().string(containsString("目的地（UN/LOCODE）")))
                .andExpect(content().string(containsString("希望到着期限（日本時間）")))
                .andExpect(content().string(containsString("Asia/Tokyo（UTC+09:00）")))
                .andExpect(content().string(containsString("貨物種別")))
                .andExpect(content().string(containsString("荷姿")))
                .andExpect(content().string(containsString("個数")))
                .andExpect(content().string(containsString("総重量（kg）")))
                .andExpect(content().string(containsString("容積（m3）")))
                .andExpect(content().string(not(containsString("error-summary"))));
    }

    @Test
    void 必須条件をそろえて提出すると日本時間の期限をUTCにして提出し見積依頼の詳細へリダイレクトして結果を示す() throws Exception {
        SubmitTransportRequestCommand expected = new SubmitTransportRequestCommand(SHIPPER, USER, COMPLETE_INPUT);
        given(commandService.submit(expected)).willReturn(SUBMITTED);

        mockMvc.perform(completeForm())
                .andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"))
                .andExpect(flash().attribute("result", "TR-2026-0001 版 1 を提出しました"));

        then(commandService).should().submit(expected);
    }

    @Test
    void 小文字と前後の空白はそろえて提出する() throws Exception {
        given(commandService.submit(any())).willReturn(SUBMITTED);

        mockMvc.perform(completeForm("origin", " jptyo ", "destination", "nlrtm"))
                .andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"));

        then(commandService).should().submit(new SubmitTransportRequestCommand(SHIPPER, USER, COMPLETE_INPUT));
    }

    @Test
    void 空欄の項目は入力なしとして提出し不足の判定はドメインに任せる() throws Exception {
        given(commandService.submit(any()))
                .willReturn(new SubmissionOutcome.Rejected(
                        new SubmissionViolations(List.of(new Violation(Item.ORIGIN, Reason.MISSING)))));

        mockMvc.perform(completeForm("origin", " "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">出発地: 入力してください</a>")));

        then(commandService)
                .should()
                .submit(new SubmitTransportRequestCommand(
                        SHIPPER,
                        USER,
                        new ShipmentTermsInput(
                                COMPLETE_INPUT.consigneeCompanyId(),
                                null,
                                COMPLETE_INPUT.destination(),
                                COMPLETE_INPUT.arrivalDeadline(),
                                COMPLETE_INPUT.cargoCategory(),
                                COMPLETE_INPUT.packageType(),
                                COMPLETE_INPUT.packageCount(),
                                COMPLETE_INPUT.grossWeightKg(),
                                COMPLETE_INPUT.volumeM3())));
    }

    @Test
    void 形式の誤りはまとめてエラー要約と項目の下に示し入力値を残して提出しない() throws Exception {
        mockMvc.perform(completeForm("origin", "TYO", "arrivalDeadline", "2026/11/02", "packageCount", "12個"))
                .andExpect(status().isOk())
                .andExpect(view().name("quotation/transport-requests/new"))
                .andExpect(model().attributeHasFieldErrors(
                                "transportRequestForm", "origin", "arrivalDeadline", "packageCount"))
                .andExpect(content().string(containsString("入力内容に 3 件の誤りがあります")))
                .andExpect(content().string(containsString("UN/LOCODE（国コード 2 文字 + 地点コード 3 文字、例: JPTYO）")))
                .andExpect(content().string(containsString(">希望到着期限: 2026-11-02 09:00 の形（日本時間）で入力してください</a>")))
                .andExpect(content().string(containsString(">個数: 1 以上の整数で入力してください</a>")))
                .andExpect(content().string(containsString("value=\"TYO\"")))
                .andExpect(content().string(containsString("href=\"#origin\"")));

        then(commandService).should(never()).submit(any());
    }

    @Test
    void 業務の規則の違反は理由と直し方をエラー要約と項目の下に示し入力値を残す() throws Exception {
        given(commandService.submit(any()))
                .willReturn(new SubmissionOutcome.Rejected(new SubmissionViolations(List.of(
                        new Violation(Item.DESTINATION, Reason.SAME_AS_ORIGIN),
                        new Violation(Item.ARRIVAL_DEADLINE, Reason.NOT_AFTER_SUBMISSION),
                        new Violation(Item.GROSS_WEIGHT_KG, Reason.TOO_MANY_DECIMALS)))));

        mockMvc.perform(completeForm("destination", "JPTYO"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors(
                                "transportRequestForm", "destination", "arrivalDeadline", "grossWeightKg"))
                .andExpect(content().string(containsString("入力内容に 3 件の誤りがあります")))
                .andExpect(content().string(containsString(">目的地: 同じ港が出発地に入っています。別の港を入力してください</a>")))
                .andExpect(content().string(containsString(">希望到着期限: 過ぎているか、提出する時刻と同じです。提出する時刻より後の日時を入力してください</a>")))
                .andExpect(content().string(containsString(">総重量（kg）: 小数点以下 3 桁までで入力してください</a>")))
                .andExpect(content().string(containsString("value=\"JPTYO\"")));
    }

    @Test
    void 特殊貨物の違反は対象外と手動窓口への相談を示す() throws Exception {
        given(commandService.submit(any()))
                .willReturn(new SubmissionOutcome.Rejected(
                        new SubmissionViolations(List.of(new Violation(Item.CARGO_CATEGORY, Reason.OUTSIDE_MVP)))));

        mockMvc.perform(completeForm("cargoCategory", "REEFER"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("この画面では受け付けていません")))
                .andExpect(content().string(containsString("営業窓口")));
    }

    @Test
    void 仮の一覧にない荷受人は誤りにする() throws Exception {
        mockMvc.perform(completeForm("consignee", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("transportRequestForm", "consignee"))
                .andExpect(content().string(containsString(">荷受人: 選択肢から選んでください</a>")));

        then(commandService).should(never()).submit(any());
    }

    private static TransportRequest underReview() {
        return TransportRequest.submit(
                ID,
                NUMBER,
                SHIPPER,
                ShipmentTermsFixture.generalCargo(),
                USER,
                new UtcInstant(Instant.parse("2026-10-05T01:00:00Z")));
    }

    private static TransportRequest routing() {
        TransportRequest request = underReview();
        request.approve(1, STAFF, "根拠", new UtcInstant(Instant.parse("2026-10-05T02:00:00Z")));
        request.markQuotationPresented(1);
        request.markRoutingRequested(1);
        return request;
    }

    private static TransportRequest booked() {
        TransportRequest request = routing();
        request.markAwaitingApproval(1);
        request.markReadyToBook(1);
        request.markBooked(1);
        return request;
    }

    private static TransportRequest sentBack() {
        TransportRequest request = underReview();
        request.sendBack(1, STAFF, "目的地の確認が必要", "目的地の港", new UtcInstant(Instant.parse("2026-10-05T03:00:00Z")));
        return request;
    }

    private static TransportRequestPage pageOf(TransportRequestSummary... items) {
        return new TransportRequestPage(List.of(items), 1, 1, items.length);
    }

    private static TransportRequestSummary summary(TransportRequestStatus status) {
        return new TransportRequestSummary(
                NUMBER,
                1,
                status,
                new UtcInstant(Instant.parse("2026-10-05T01:00:00Z")),
                new UtcInstant(Instant.parse("2026-10-05T01:00:00Z")),
                new Location("JPTYO"),
                new Location("NLRTM"),
                ShipmentTermsFixture.ARRIVAL_DEADLINE,
                CargoCategory.GENERAL);
    }

    /** 出し直しの画面の入力。{@code overrides} は「項目名, 値」の組。 */
    private static MockHttpServletRequestBuilder resubmitForm(String... overrides) {
        return completeForm(post("/customer/transport-requests/TR-2026-0001/versions"), overrides);
    }

    @Test
    void 見積依頼の一覧はログインした荷主担当者の企業の輸送要求を状態といま誰の対応待ちかとともに示す() throws Exception {
        given(queryService.findPage(SHIPPER, 1)).willReturn(pageOf(summary(TransportRequestStatus.DRAFT)));

        mockMvc.perform(get("/customer/transport-requests"))
                .andExpect(status().isOk())
                .andExpect(view().name("quotation/transport-requests/list"))
                .andExpect(content().string(containsString("TR-2026-0001")))
                .andExpect(content().string(containsString("差戻し（お客様の対応待ち）")))
                .andExpect(content().string(containsString("JPTYO → NLRTM")))
                .andExpect(content().string(containsString("2026-10-05 10:00 Asia/Tokyo（UTC+09:00）")))
                .andExpect(content().string(not(containsString(ID.value().toString()))));

        then(queryService).should().findPage(SHIPPER, 1);
    }

    @Test
    void 見積依頼の一覧は頁の指定を照会に渡し頁の送りと現在の頁を示す() throws Exception {
        given(queryService.findPage(SHIPPER, 2))
                .willReturn(new TransportRequestPage(List.of(summary(TransportRequestStatus.DRAFT)), 2, 3, 120));

        mockMvc.perform(get("/customer/transport-requests").param("page", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("120 件中 51〜51 件")))
                .andExpect(content().string(containsString("2 / 3 頁")))
                .andExpect(content().string(containsString("/customer/transport-requests?page=1")))
                .andExpect(content().string(containsString("/customer/transport-requests?page=3")));
    }

    @Test
    void 見積依頼の一覧は頁が1つなら頁の送りを出さない() throws Exception {
        given(queryService.findPage(SHIPPER, 1)).willReturn(pageOf(summary(TransportRequestStatus.DRAFT)));

        mockMvc.perform(get("/customer/transport-requests"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("頁"))));
    }

    @Test
    void 見積依頼の一覧は数字でない頁の指定を1頁目として扱う() throws Exception {
        given(queryService.findPage(SHIPPER, 1)).willReturn(pageOf(summary(TransportRequestStatus.DRAFT)));

        mockMvc.perform(get("/customer/transport-requests").param("page", "abc"))
                .andExpect(status().isOk());

        then(queryService).should().findPage(SHIPPER, 1);
    }

    @Test
    void 見積依頼の一覧は照会が丸めた頁の番号を示す() throws Exception {
        given(queryService.findPage(SHIPPER, 99))
                .willReturn(new TransportRequestPage(List.of(summary(TransportRequestStatus.DRAFT)), 3, 3, 120));

        mockMvc.perform(get("/customer/transport-requests").param("page", "99"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("3 / 3 頁")));
    }

    @Test
    void 見積依頼の一覧は荷主のホームなので入口の一覧へ戻るリンクを出さない() throws Exception {
        given(queryService.findPage(SHIPPER, 1)).willReturn(pageOf(summary(TransportRequestStatus.DRAFT)));

        mockMvc.perform(get("/customer/transport-requests"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("入口の一覧へ戻る"))));
    }

    @Test
    void 見積依頼の詳細に業務番号と版と状態と輸送条件と日本時間の提出時刻を示し内部のIDを出さない() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReview()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(status().isOk())
                .andExpect(view().name("quotation/transport-requests/detail"))
                .andExpect(content().string(containsString("TR-2026-0001 版 1")))
                .andExpect(content().string(containsString("審査中（A 社の対応待ち）")))
                .andExpect(content().string(containsString("営業担当者が内容を審査しています")))
                .andExpect(content().string(containsString("NLRTM")))
                .andExpect(content().string(containsString("2026-10-05 10:00 Asia/Tokyo（UTC+09:00）")))
                .andExpect(content().string(not(containsString("編集して出し直す"))))
                .andExpect(content().string(not(containsString("<dt>差戻しの理由</dt>"))))
                .andExpect(content().string(not(containsString(ID.value().toString()))));
    }

    @Test
    void 差し戻された見積依頼の詳細は差戻しの理由と不足事項と編集への入口を示し判断者は出さない() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(sentBack()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("差戻し（お客様の対応待ち）")))
                .andExpect(content().string(containsString("目的地の確認が必要")))
                .andExpect(content().string(containsString("目的地の港")))
                .andExpect(content().string(containsString("編集して出し直す")))
                .andExpect(content().string(not(containsString(STAFF.value().toString()))));
    }

    @Test
    void 差戻しの不足事項は改行を保って示し空ならなしと示す() throws Exception {
        TransportRequest withItems = underReviewWithInvoice();
        withItems.sendBack(
                1, STAFF, "直してください", "梱包明細\n商業送り状の宛先", new UtcInstant(Instant.parse("2026-10-05T03:00:00Z")));
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(withItems));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd class=\"app-preline\">梱包明細\n商業送り状の宛先</dd>")));

        TransportRequest withoutItems = underReviewWithInvoice();
        withoutItems.sendBack(1, STAFF, "直してください", "", new UtcInstant(Instant.parse("2026-10-05T03:00:00Z")));
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(withoutItems));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd class=\"app-preline\">（なし）</dd>")));
    }

    @Test
    void 出し直せなかった理由は結果と分けて警告として示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReviewWithInvoice()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001").flashAttr("problem", "出し直せませんでした"))
                .andExpect(content()
                        .string(containsString("<div class=\"alert alert-warning\" role=\"alert\">出し直せませんでした</div>")))
                .andExpect(content().string(not(containsString("role=\"status\""))));
    }

    @Test
    void 提示済みの見積りがあれば詳細に料金根拠と有効期限と経路方針と確定の旨を示し社内承認者は出さない() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), request.id(), 1, 1);
        quotation.calculate(QuotationFixture.completeInput(), new UtcInstant(Instant.parse("2026-10-05T04:00:00Z")));
        quotation.presentInternally(
                new UserId(UUID.randomUUID()), new UtcInstant(Instant.parse("2026-10-05T04:00:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<h2 id=\"quotation-title\">見積り</h2>")))
                .andExpect(content().string(containsString("燃料調整金")))
                .andExpect(content().string(containsString("3,730.00 USD")))
                .andExpect(content().string(containsString("2099-10-08 18:00 Asia/Tokyo（UTC+09:00）")))
                .andExpect(content().string(not(containsString("（UTC 2099-10-08 09:00）"))))
                .andExpect(content().string(containsString("詳細な経路は、経路設計者の承認後に確定します。")))
                .andExpect(
                        content()
                                .string(
                                        containsString(
                                                "<a href=\"/customer/transport-requests/TR-2026-0001/quotations/1/response\">見積りに回答する</a>")))
                .andExpect(content().string(not(containsString("次の更新で画面からできるようになります"))))
                .andExpect(content().string(not(containsString("承認者"))));
    }

    @Test
    void 辞退した見積りは辞退の日時と理由を示し期限切れの文と回答の入口を出さない() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), request.id(), 1, 1);
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-05T04:00:00Z"));
        quotation.calculate(QuotationFixture.completeInput(), at);
        quotation.presentInternally(new UserId(UUID.randomUUID()), at);
        quotation.decline(USER, "他社で進めるため", new UtcInstant(Instant.parse("2026-10-06T00:30:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content()
                        .string(containsString(
                                "2026-10-06 09:30 Asia/Tokyo（UTC+09:00）にこの見積りを辞退しました（理由: 他社で進めるため）。読み取り専用です。")))
                .andExpect(content().string(not(containsString("を過ぎたため、この見積りは使えません"))))
                .andExpect(content().string(not(containsString("/response"))));
    }

    @Test
    void 詳細経路設計を依頼した見積りは依頼済みと回答の日時を示し回答の入口を出さない() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), request.id(), 1, 1);
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-05T04:00:00Z"));
        quotation.calculate(QuotationFixture.completeInput(), at);
        quotation.presentInternally(new UserId(UUID.randomUUID()), at);
        quotation.requestRouteDesign(USER, new UtcInstant(Instant.parse("2026-10-06T00:30:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("見積 1（詳細経路設計を依頼済み）")))
                .andExpect(
                        content().string(containsString("2026-10-06 09:30 Asia/Tokyo（UTC+09:00）にこの見積りで詳細経路設計を依頼しました。")))
                .andExpect(content().string(not(containsString("/response"))));
    }

    /** 経路版を割り当てた見積り（荷主承認待ち。有効期限 2099-10-08T09:00:00Z。Bolt 20）。 */
    private static Quotation awaitingApproval(TransportRequestId transportRequestId) {
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), transportRequestId, 1, 1);
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-05T04:00:00Z"));
        quotation.calculate(QuotationFixture.completeInput(), at);
        quotation.presentInternally(new UserId(UUID.randomUUID()), at);
        quotation.requestRouteDesign(USER, new UtcInstant(Instant.parse("2026-10-06T00:30:00Z")));
        quotation.assignRoute(QuotationFixture.assignedRoute(), new UtcInstant(Instant.parse("2026-10-07T05:01:00Z")));
        quotation.clearDomainEvents();
        return quotation;
    }

    @Test
    void 経路版を割り当てた見積りは確定した経路と承認への入口を示す() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(awaitingApproval(request.id())));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("見積 1（見積りと経路の承認待ち）")))
                .andExpect(content().string(containsString("確定した経路（RC-2026-0001 経路版 1）")))
                // 経路の表の読み上げの名前は社内の語「区間」を使わない（Bolt 37f3 の行 3）
                .andExpect(content().string(containsString("aria-label=\"確定した経路の航海（RC-2026-0001 経路版 1）\"")))
                .andExpect(content().string(not(containsString("区間"))))
                .andExpect(content().string(containsString("JPTYO → SGSIN")))
                .andExpect(
                        content()
                                .string(
                                        containsString(
                                                "<a href=\"/customer/transport-requests/TR-2026-0001/quotations/1/approval\">見積りと経路を確かめて承認へ</a>")))
                .andExpect(content().string(not(containsString("/response"))));
    }

    @Test
    void 承認した見積りは承認の日時と担当営業が本予約を確定する旨を示し承認の入口を出さない() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation quotation = awaitingApproval(request.id());
        quotation.approveByShipper(USER, new UtcInstant(Instant.parse("2026-10-07T06:00:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("見積 1（承認済み）")))
                .andExpect(content()
                        .string(containsString(
                                "2026-10-07 15:00 Asia/Tokyo（UTC+09:00）にこの見積りと経路を承認しました。担当営業が本予約を確定します。確定したらご連絡します。")))
                .andExpect(content().string(not(containsString("/approval"))));
    }

    @Test
    void 承認の前に失効した見積りは承認の入口を出さず新しい見積りの依頼を案内する() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), request.id(), 1, 1);
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-05T04:00:00Z"));
        quotation.calculate(
                new QuotationInput(
                        QuotationFixture.completeInput().lines(),
                        QuotationFixture.completeInput().currency(),
                        new UtcInstant(Instant.parse("2026-10-05T12:00:00Z")),
                        QuotationFixture.completeInput().via(),
                        QuotationFixture.completeInput().departureAt(),
                        QuotationFixture.completeInput().arrivalAt()),
                at);
        quotation.presentInternally(new UserId(UUID.randomUUID()), at);
        quotation.requestRouteDesign(USER, new UtcInstant(Instant.parse("2026-10-05T05:00:00Z")));
        quotation.assignRoute(QuotationFixture.assignedRoute(), new UtcInstant(Instant.parse("2026-10-05T13:00:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content()
                        .string(containsString(
                                "有効期限（2026-10-05 21:00 Asia/Tokyo（UTC+09:00））を過ぎたため承認できません。新しい見積りは担当営業にご依頼ください。")))
                .andExpect(content().string(not(containsString("/approval"))))
                .andExpect(content().string(not(containsString("詳細経路設計は依頼済みのまま進めています"))));
    }

    // 荷主の承認の後に失効した見積りの再見積りともう一度の承認（D-85。Bolt 35d）。時計は 2026-10-06T01:00:00Z。
    // 見積り 1 は 2026-10-05T12:00:00Z に失効し、経路は 2026-10-05T05:30:00Z に確定、見積り 2 は 2026-10-06T00:00:00Z に提示

    private static final String AFTER_APPROVAL_EXPIRED =
            "承認の後に有効期限（2026-10-05 21:00 Asia/Tokyo（UTC+09:00））を過ぎました。用意できたら、もう一度承認をお願いします。";
    private static final String REQUOTING_GUIDANCE = "承認の後に見積りの有効期限を過ぎました。担当営業が新しい見積りを用意しています。";
    private static final String REAPPROVAL_GUIDANCE = "料金と有効期限を出し直した見積りが届きました。もう一度承認してください。";
    private static final String REAPPROVAL_NOTICE = "承認いただいた経路のまま、料金と有効期限を出し直した見積りです。";
    private static final String ROUTING_REQUESTED_NOTICE = "にこの見積りで詳細経路設計を依頼しました。";
    private static final UtcInstant REQUOTED_AT = new UtcInstant(Instant.parse("2026-10-05T23:00:00Z"));
    private static final UtcInstant REPRESENTED_AT = new UtcInstant(Instant.parse("2026-10-06T00:00:00Z"));

    private static TransportRequest awaitingApprovalRequest() {
        TransportRequest request = routing();
        request.markAwaitingApproval(1);
        return request;
    }

    private static TransportRequest readyToBook() {
        TransportRequest request = awaitingApprovalRequest();
        request.markReadyToBook(1);
        return request;
    }

    /** 荷主が承認した後、2026-10-05T12:00:00Z に有効期限を過ぎた見積り 1（状態は承認済みのまま）。 */
    private static Quotation approvedThenExpired(TransportRequestId transportRequestId) {
        return approvedThenExpired(
                transportRequestId, QuotationFixture.assignedRoute().legs());
    }

    /** 割り当てる経路の区間を替えた {@link #approvedThenExpired(TransportRequestId)}（出発済みの見本。Bolt 37e4）。 */
    private static Quotation approvedThenExpired(TransportRequestId transportRequestId, List<AssignedRouteLeg> legs) {
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), transportRequestId, 1, 1);
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-05T04:00:00Z"));
        quotation.calculate(
                new QuotationInput(
                        QuotationFixture.completeInput().lines(),
                        QuotationFixture.completeInput().currency(),
                        new UtcInstant(Instant.parse("2026-10-05T12:00:00Z")),
                        QuotationFixture.completeInput().via(),
                        QuotationFixture.completeInput().departureAt(),
                        QuotationFixture.completeInput().arrivalAt()),
                at);
        quotation.presentInternally(new UserId(UUID.randomUUID()), at);
        quotation.requestRouteDesign(USER, new UtcInstant(Instant.parse("2026-10-05T05:00:00Z")));
        AssignedRoute fixture = QuotationFixture.assignedRoute();
        quotation.assignRoute(
                new AssignedRoute(
                        fixture.routingCaseNumber(),
                        fixture.routeVersionNo(),
                        new UtcInstant(Instant.parse("2026-10-05T05:30:00Z")),
                        legs),
                new UtcInstant(Instant.parse("2026-10-05T06:00:00Z")));
        quotation.approveByShipper(USER, new UtcInstant(Instant.parse("2026-10-05T07:00:00Z")));
        quotation.clearDomainEvents();
        return quotation;
    }

    /** 見積り 1 を再見積りして算出した見積り 2（経路を引き継いだ承認待ち）。見積り 1 は失効を記録する。 */
    private static Quotation requoted(Quotation old, UtcInstant expiresAt) {
        Quotation next = Quotation.create(new QuotationId(UUID.randomUUID()), old.transportRequestId(), 1, 2);
        next.calculate(
                new QuotationInput(
                        QuotationFixture.completeInput().lines(),
                        QuotationFixture.completeInput().currency(),
                        expiresAt,
                        QuotationFixture.completeInput().via(),
                        QuotationFixture.completeInput().departureAt(),
                        QuotationFixture.completeInput().arrivalAt()),
                REQUOTED_AT);
        assertThat(old.requoteInto(next, REQUOTED_AT)).isEmpty();
        return next;
    }

    /** 見積り 2 を提示した（荷主承認待ち。再承認の見積り）。 */
    private static Quotation represented(Quotation next) {
        assertThat(next.presentInternally(new UserId(UUID.randomUUID()), REPRESENTED_AT))
                .isEmpty();
        next.clearDomainEvents();
        assertThat(next.isPresentedForReapproval()).isTrue();
        return next;
    }

    @Test
    void 承認の後に失効した見積りは担当営業が新しい見積りを用意すると1文だけ示し依頼の文も予約の扱いの連絡も出さない() throws Exception {
        TransportRequest request = readyToBook();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER))
                .willReturn(List.of(approvedThenExpired(request.id())));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString(AFTER_APPROVAL_EXPIRED)))
                .andExpect(content().string(containsString("<dd>見積り作成中（A 社の対応待ち）</dd>")))
                .andExpect(content().string(containsString(REQUOTING_GUIDANCE)))
                .andExpect(content().string(not(containsString("見積りと経路を承認いただきました"))))
                .andExpect(content().string(not(containsString("本予約の扱いは担当営業からご連絡します"))))
                .andExpect(content().string(not(containsString("担当営業にご依頼ください"))))
                .andExpect(content().string(not(containsString(ROUTING_REQUESTED_NOTICE))))
                .andExpect(content().string(not(containsString("確定したらご連絡します"))));
    }

    @Test
    void 再見積りの後で提示の前は失効を記録した見積り1に承認の後の失効の1文だけを示し使えない旨を出さない() throws Exception {
        TransportRequest request = readyToBook();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation old = approvedThenExpired(request.id());
        requoted(old, QuotationFixture.EXPIRES_AT);
        assertThat(old.status()).isEqualTo(QuotationStatus.EXPIRED);
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(old));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("見積 1（失効）")))
                .andExpect(content().string(containsString(AFTER_APPROVAL_EXPIRED)))
                .andExpect(content().string(containsString("<dd>見積り作成中（A 社の対応待ち）</dd>")))
                .andExpect(content().string(containsString(REQUOTING_GUIDANCE)))
                .andExpect(content().string(not(containsString("この見積りは使えません"))))
                .andExpect(content().string(not(containsString("本予約の扱いは担当営業からご連絡します"))));
    }

    @Test
    void 再承認の見積りは輸送要求が予約待ちのままでも荷主承認待ちと再承認の案内を示し依頼の文を出さない() throws Exception {
        TransportRequest request = readyToBook();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation old = approvedThenExpired(request.id());
        Quotation next = represented(requoted(old, QuotationFixture.EXPIRES_AT));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(next, old));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>見積りと経路の承認待ち（お客様の対応待ち）</dd>")))
                .andExpect(content().string(containsString(REAPPROVAL_GUIDANCE)))
                .andExpect(content().string(containsString("見積 2（見積りと経路の承認待ち）")))
                .andExpect(content().string(containsString(REAPPROVAL_NOTICE)))
                .andExpect(content().string(containsString("/quotations/2/approval\">見積りと経路を確かめて承認へ</a>")))
                .andExpect(content().string(not(containsString(ROUTING_REQUESTED_NOTICE))))
                .andExpect(content().string(not(containsString("見積りと経路を承認いただきました"))))
                .andExpect(content().string(containsString("見積 1（失効）")));
    }

    @Test
    void 再承認の見積りは輸送要求が荷主承認待ちに戻った後も同じ再承認の案内を示す() throws Exception {
        TransportRequest request = readyToBook();
        request.returnToAwaitingApproval(1);
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation old = approvedThenExpired(request.id());
        Quotation next = represented(requoted(old, QuotationFixture.EXPIRES_AT));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(next, old));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>見積りと経路の承認待ち（お客様の対応待ち）</dd>")))
                .andExpect(content().string(containsString(REAPPROVAL_GUIDANCE)))
                .andExpect(content().string(not(containsString("経路が確定しました。"))))
                .andExpect(content().string(containsString(REAPPROVAL_NOTICE)));
    }

    @Test
    void もう一度承認した見積りは輸送要求が荷主承認待ちのままでも予約待ちと示し依頼の文を出さない() throws Exception {
        TransportRequest request = readyToBook();
        request.returnToAwaitingApproval(1);
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation old = approvedThenExpired(request.id());
        Quotation next = represented(requoted(old, QuotationFixture.EXPIRES_AT));
        next.approveByShipper(USER, new UtcInstant(Instant.parse("2026-10-06T00:30:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(next, old));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>予約待ち（A 社の対応待ち）</dd>")))
                .andExpect(content().string(containsString("見積りと経路を承認いただきました。")))
                .andExpect(content()
                        .string(containsString(
                                "2026-10-06 09:30 Asia/Tokyo（UTC+09:00）にこの見積りと経路を承認しました。担当営業が本予約を確定します。")))
                .andExpect(content().string(not(containsString(ROUTING_REQUESTED_NOTICE))))
                .andExpect(content().string(not(containsString(REAPPROVAL_NOTICE))));
    }

    @Test
    void 再承認の前にまた失効した見積りは承認できない旨を示し依頼の文を出さず状態は荷主承認待ち() throws Exception {
        TransportRequest request = readyToBook();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation old = approvedThenExpired(request.id());
        Quotation next = represented(requoted(old, new UtcInstant(Instant.parse("2026-10-06T00:30:00Z"))));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(next, old));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>見積りと経路の承認待ち（お客様の対応待ち）</dd>")))
                .andExpect(content().string(containsString("経路が確定しました。見積りと経路を確かめて承認してください。")))
                .andExpect(content().string(containsString("を過ぎたため承認できません。新しい見積りは担当営業にご依頼ください。")))
                .andExpect(content().string(not(containsString(ROUTING_REQUESTED_NOTICE))))
                .andExpect(content().string(not(containsString(REAPPROVAL_NOTICE))))
                .andExpect(content().string(not(containsString("/approval"))));
    }

    @Test
    void 予約確定済みの後に期限を過ぎた見積りは承認の記録と依頼の文だけを示しもう一度の承認を求めない() throws Exception {
        TransportRequest request = booked();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER))
                .willReturn(List.of(approvedThenExpired(request.id())));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>予約確定済み</dd>")))
                .andExpect(
                        content().string(containsString("2026-10-05 16:00 Asia/Tokyo（UTC+09:00）にこの見積りと経路を承認しました。</p>")))
                .andExpect(content().string(containsString(ROUTING_REQUESTED_NOTICE)))
                .andExpect(content().string(not(containsString("もう一度承認"))))
                .andExpect(content().string(not(containsString("本予約の扱いは担当営業からご連絡します"))));
    }

    @Test
    void 通常の荷主承認待ちの見積りは今のままの案内と依頼の文と承認の入口を示し再承認の文を出さない() throws Exception {
        TransportRequest request = awaitingApprovalRequest();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(awaitingApproval(request.id())));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>見積りと経路の承認待ち（お客様の対応待ち）</dd>")))
                .andExpect(content().string(containsString("経路が確定しました。見積りと経路を確かめて承認してください。")))
                .andExpect(content().string(containsString(ROUTING_REQUESTED_NOTICE)))
                .andExpect(content().string(containsString("/quotations/1/approval\">見積りと経路を確かめて承認へ</a>")))
                .andExpect(content().string(not(containsString(REAPPROVAL_GUIDANCE))))
                .andExpect(content().string(not(containsString(REAPPROVAL_NOTICE))));
    }

    @Test
    void 通常の承認済みの見積りは予約待ちの今のままの案内と依頼の文と承認の文を示す() throws Exception {
        TransportRequest request = readyToBook();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation quotation = awaitingApproval(request.id());
        quotation.approveByShipper(USER, new UtcInstant(Instant.parse("2026-10-07T06:00:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>予約待ち（A 社の対応待ち）</dd>")))
                .andExpect(content().string(containsString("見積りと経路を承認いただきました。")))
                .andExpect(content().string(containsString(ROUTING_REQUESTED_NOTICE)))
                .andExpect(content().string(containsString("にこの見積りと経路を承認しました。担当営業が本予約を確定します。")))
                .andExpect(content().string(not(containsString("もう一度承認"))));
    }

    @Test
    void 予約待ちでもう一度承認した見積りは予約待ちの案内と承認の文だけを示し依頼の文を出さない() throws Exception {
        TransportRequest request = readyToBook();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation old = approvedThenExpired(request.id());
        Quotation next = represented(requoted(old, QuotationFixture.EXPIRES_AT));
        next.approveByShipper(USER, new UtcInstant(Instant.parse("2026-10-06T00:30:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(next, old));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>予約待ち（A 社の対応待ち）</dd>")))
                .andExpect(content().string(containsString("見積りと経路を承認いただきました。")))
                .andExpect(content().string(containsString("にこの見積りと経路を承認しました。担当営業が本予約を確定します。")))
                .andExpect(content().string(not(containsString(ROUTING_REQUESTED_NOTICE))))
                .andExpect(content().string(not(containsString("もう一度承認"))));
    }

    @Test
    void 予約確定済みの後のもう一度承認した見積りは期限を過ぎても承認の記録だけを示し依頼の文を出さない() throws Exception {
        TransportRequest request = booked();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation old = approvedThenExpired(request.id());
        Quotation next = represented(requoted(old, new UtcInstant(Instant.parse("2026-10-06T00:50:00Z"))));
        next.approveByShipper(USER, new UtcInstant(Instant.parse("2026-10-06T00:30:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(next, old));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>予約確定済み</dd>")))
                .andExpect(
                        content().string(containsString("2026-10-06 09:30 Asia/Tokyo（UTC+09:00）にこの見積りと経路を承認しました。</p>")))
                .andExpect(content().string(not(containsString(ROUTING_REQUESTED_NOTICE))))
                .andExpect(content().string(not(containsString("もう一度承認"))));
    }

    @Test
    void 見積依頼の一覧は予約待ちと荷主承認待ちの見積依頼の状態を荷主に見える最新の見積りから示す() throws Exception {
        TransportRequestNumber second = new TransportRequestNumber(2026, 2);
        TransportRequestNumber third = new TransportRequestNumber(2026, 3);
        TransportRequestNumber fourth = new TransportRequestNumber(2026, 4);
        given(queryService.findPage(SHIPPER, 1))
                .willReturn(pageOf(
                        summary(NUMBER, TransportRequestStatus.READY_TO_BOOK),
                        summary(second, TransportRequestStatus.AWAITING_APPROVAL),
                        summary(third, TransportRequestStatus.READY_TO_BOOK),
                        summary(fourth, TransportRequestStatus.ROUTING)));
        UtcInstant presented = new UtcInstant(Instant.parse("2026-10-05T04:00:00Z"));
        UtcInstant responded = new UtcInstant(Instant.parse("2026-10-05T05:00:00Z"));
        given(quotationQueryService.findLatestVisibleSummaries(eq(SHIPPER), anyCollection()))
                .willReturn(List.of(
                        // 再承認の見積り（提示の前に回答した＝回答を引き継いだ）。輸送要求は DE-24 の受け取りの前で予約待ち
                        new ShipperLatestQuotationSummary(
                                NUMBER,
                                QuotationStatus.AWAITING_SHIPPER_APPROVAL,
                                QuotationFixture.EXPIRES_AT,
                                null,
                                REPRESENTED_AT,
                                responded),
                        // 承認済み。輸送要求は DE-04 の受け取りの前で荷主承認待ち
                        new ShipperLatestQuotationSummary(
                                second,
                                QuotationStatus.APPROVED,
                                QuotationFixture.EXPIRES_AT,
                                new UtcInstant(Instant.parse("2026-10-05T07:00:00Z")),
                                presented,
                                responded),
                        // 承認の後に失効
                        new ShipperLatestQuotationSummary(
                                third,
                                QuotationStatus.APPROVED,
                                new UtcInstant(Instant.parse("2026-10-05T12:00:00Z")),
                                new UtcInstant(Instant.parse("2026-10-05T07:00:00Z")),
                                presented,
                                responded)));

        mockMvc.perform(get("/customer/transport-requests"))
                .andExpect(content().string(row(NUMBER, "見積りと経路の承認待ち（お客様の対応待ち）")))
                .andExpect(content().string(row(second, "予約待ち（A 社の対応待ち）")))
                .andExpect(content().string(row(third, "見積り作成中（A 社の対応待ち）")))
                .andExpect(content().string(row(fourth, "経路設計中（A 社の対応待ち）")));
    }

    private static TransportRequestSummary summary(TransportRequestNumber number, TransportRequestStatus status) {
        return new TransportRequestSummary(
                number,
                1,
                status,
                new UtcInstant(Instant.parse("2026-10-05T01:00:00Z")),
                new UtcInstant(Instant.parse("2026-10-05T01:00:00Z")),
                new Location("JPTYO"),
                new Location("NLRTM"),
                ShipmentTermsFixture.ARRIVAL_DEADLINE,
                CargoCategory.GENERAL);
    }

    /** 一覧の 1 行の業務番号から状態までの HTML（list.html の並び）。 */
    private static Matcher<String> row(TransportRequestNumber number, String status) {
        return matchesPattern(Pattern.compile(
                "(?s).*" + number.text() + "</a></td>\\s*<td>1</td>\\s*<td>" + Pattern.quote(status) + "</td>.*"));
    }

    @Test
    void 置換済みの見積りは新しい見積りの準備中と示し依頼の案内と回答の案内は出さない() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), request.id(), 1, 1);
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-05T04:00:00Z"));
        quotation.calculate(QuotationFixture.completeInput(), at);
        quotation.presentInternally(new UserId(UUID.randomUUID()), at);
        quotation.replaceWith(new QuotationId(UUID.randomUUID()), at);
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("見積 1（新しい見積りに置き換え）")))
                .andExpect(content().string(containsString("この見積りは読み取り専用です。担当営業が新しい見積りを準備しています。提示されるまでお待ちください。")))
                .andExpect(content().string(not(containsString("担当営業にご依頼ください"))))
                .andExpect(content().string(not(containsString("この見積りへの回答"))));
    }

    @Test
    void 提示済みのまま有効期限を過ぎた見積りは失効と読み取り専用で示し新しい見積りの依頼を案内する() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-05T00:00:00Z"));
        QuotationInput standard = QuotationFixture.completeInput();
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), request.id(), 1, 1);
        quotation.calculate(
                new QuotationInput(
                        standard.lines(),
                        standard.currency(),
                        new UtcInstant(Instant.parse("2026-10-05T12:00:00Z")),
                        standard.via(),
                        standard.departureAt(),
                        standard.arrivalAt()),
                at);
        quotation.presentInternally(new UserId(UUID.randomUUID()), at);
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("見積 1（失効）")))
                .andExpect(content()
                        .string(containsString("有効期限（2026-10-05 21:00 Asia/Tokyo（UTC+09:00））を過ぎたため、"
                                + "この見積りは使えません（読み取り専用）。新しい見積りは担当営業にご依頼ください。")))
                .andExpect(content().string(not(containsString("この見積りへの回答"))));
    }

    @Test
    void 経路設計中に有効期限を過ぎた見積りは依頼済みのまま進めていると示し新しい見積りの依頼を求めない() throws Exception {
        TransportRequest request = routing();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-05T00:00:00Z"));
        QuotationInput standard = QuotationFixture.completeInput();
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), request.id(), 1, 1);
        quotation.calculate(
                new QuotationInput(
                        standard.lines(),
                        standard.currency(),
                        new UtcInstant(Instant.parse("2026-10-05T12:00:00Z")),
                        standard.via(),
                        standard.departureAt(),
                        standard.arrivalAt()),
                at);
        quotation.presentInternally(new UserId(UUID.randomUUID()), at);
        quotation.requestRouteDesign(USER, new UtcInstant(Instant.parse("2026-10-05T03:00:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("経路設計中（A 社の対応待ち）")))
                .andExpect(
                        content().string(containsString("2026-10-05 12:00 Asia/Tokyo（UTC+09:00）にこの見積りで詳細経路設計を依頼しました。")))
                .andExpect(content()
                        .string(containsString("有効期限（2026-10-05 21:00 Asia/Tokyo（UTC+09:00））を過ぎました。"
                                + "詳細経路設計は依頼済みのまま進めています。料金の扱いは担当営業からご連絡します。")))
                .andExpect(content().string(not(containsString("新しい見積りは担当営業にご依頼ください"))))
                .andExpect(content().string(not(containsString("/response"))));
    }

    @Test
    void 条件の表の総重量と容積は不要な0を落とし整数部に桁区切りを入れて示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReview()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<dd>8,400</dd>")))
                .andExpect(content().string(containsString("<dd>32.5</dd>")));
    }

    @Test
    void 経路設計中の見積依頼は詳細と一覧でA社の対応待ちと示し連絡は担当営業からと案内する() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(routing()));
        given(queryService.findPage(SHIPPER, 1)).willReturn(pageOf(summary(TransportRequestStatus.ROUTING)));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>経路設計中（A 社の対応待ち）</dd>")))
                .andExpect(content().string(containsString("経路設計者が詳細な経路を設計しています。承認の準備ができたら担当営業からご連絡します。")));
        mockMvc.perform(get("/customer/transport-requests"))
                .andExpect(content().string(containsString("経路設計中（A 社の対応待ち）")));
    }

    @Test
    void 予約確定済みの見積依頼は詳細と一覧で予約確定済みと示し追跡の状況は予約一覧へ案内する() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(booked()));
        given(queryService.findPage(SHIPPER, 1)).willReturn(pageOf(summary(TransportRequestStatus.BOOKED)));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<dd>予約確定済み</dd>")))
                // リンクは案内の文の中に置き、リンクの目的が同じ文から分かるようにする（WCAG 2.4.4。Bolt 29b の開発レビュー）
                .andExpect(content()
                        .string(containsString(
                                "本予約を確定しました。追跡番号と追跡の状況は<a href=\"/customer/bookings\">予約一覧</a>で確かめられます。")))
                .andExpect(content().string(not(containsString("追跡の開始の準備中"))));
        mockMvc.perform(get("/customer/transport-requests"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("予約確定済み")))
                .andExpect(content().string(not(containsString("追跡の開始の準備中"))));
    }

    @Test
    void 予約確定済みの見積依頼では承認した見積りに承認の記録だけを示し確定の前の約束を出さない() throws Exception {
        TransportRequest request = booked();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation quotation = awaitingApproval(request.id());
        quotation.approveByShipper(USER, new UtcInstant(Instant.parse("2026-10-07T06:00:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(status().isOk())
                .andExpect(
                        content().string(containsString("2026-10-07 15:00 Asia/Tokyo（UTC+09:00）にこの見積りと経路を承認しました。</p>")))
                .andExpect(content().string(not(containsString("担当営業が本予約を確定します。"))));
    }

    @Test
    void 予約確定済みでない見積依頼の詳細には予約一覧への案内を出さない() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(routing()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(status().isOk())
                // ナビの「予約」も同じ行き先なので、本文の案内のリンク（名前は行き先の見出しの「予約一覧」）で確かめる
                .andExpect(content().string(not(containsString("href=\"/customer/bookings\">予約一覧</a>"))));
    }

    @Test
    void 新しい見積りの下に以前の見積りを読み取り専用で並べる() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-05T04:00:00Z"));
        Quotation latest = Quotation.create(new QuotationId(UUID.randomUUID()), request.id(), 1, 2);
        latest.calculate(QuotationFixture.completeInput(), at);
        latest.presentInternally(new UserId(UUID.randomUUID()), at);
        Quotation old = Quotation.create(new QuotationId(UUID.randomUUID()), request.id(), 1, 1);
        old.calculate(QuotationFixture.completeInput(), at);
        old.presentInternally(new UserId(UUID.randomUUID()), at);
        old.replaceWith(latest.id(), at);
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(latest, old));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("見積 2（提示済み）")))
                .andExpect(content().string(containsString("/quotations/2/response\">見積りに回答する</a>")))
                .andExpect(content().string(not(containsString("/quotations/1/response"))))
                .andExpect(content().string(containsString("以前の見積り（読み取り専用）")))
                .andExpect(content().string(containsString("見積 1（新しい見積りに置き換え）")));
    }

    @Test
    void 提示済みの見積りがなければ見積りの節を出さない() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReviewWithInvoice()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(not(containsString("quotation-title"))));
    }

    @Test
    void 詳細はログインした荷主担当者の企業で絞って照会し他社や存在しない番号は見つからない() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.empty());

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001")).andExpect(status().isNotFound());
        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/edit")).andExpect(status().isNotFound());

        then(queryService).should(times(2)).findByNumber(NUMBER, SHIPPER);
    }

    @Test
    void 業務番号の形式でない詳細は見つからない() throws Exception {
        mockMvc.perform(get("/customer/transport-requests/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound());

        then(queryService).should(never()).findByNumber(any(), any());
    }

    @Test
    void 完了画面は詳細に統合してなくした() throws Exception {
        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/submitted"))
                .andExpect(status().isNotFound());
    }

    @Test
    void 下書きの編集画面は現在の版の輸送条件を日本時間の期限で初期値にし新しい版になる旨を示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(sentBack()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("quotation/transport-requests/new"))
                .andExpect(model().attribute(
                                "transportRequestForm",
                                org.hamcrest.Matchers.allOf(
                                        org.hamcrest.Matchers.hasProperty(
                                                "destination", org.hamcrest.Matchers.is("NLRTM")),
                                        org.hamcrest.Matchers.hasProperty(
                                                "arrivalDeadline", org.hamcrest.Matchers.is("2099-11-02 09:00")),
                                        org.hamcrest.Matchers.hasProperty(
                                                "packageType", org.hamcrest.Matchers.is("PALLET")),
                                        org.hamcrest.Matchers.hasProperty(
                                                "grossWeightKg", org.hamcrest.Matchers.is("8400")))))
                .andExpect(content().string(containsString("見積依頼の編集")))
                .andExpect(content().string(containsString("出し直すと版 2 になります。業務番号は変わりません")))
                .andExpect(content()
                        .string(containsString("action=\"/customer/transport-requests/TR-2026-0001/versions\"")))
                .andExpect(content().string(containsString("出し直す")));
    }

    @Test
    void Bolt45_1_自社の過去の見積依頼から複製すると輸送条件を引き継ぎ希望到着期限は空で再入力を求める() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReview()));

        mockMvc.perform(get("/customer/transport-requests/new").param("copyFrom", "TR-2026-0001"))
                .andExpect(status().isOk())
                .andExpect(view().name("quotation/transport-requests/new"))
                .andExpect(model().attribute(
                                "transportRequestForm",
                                org.hamcrest.Matchers.allOf(
                                        org.hamcrest.Matchers.hasProperty(
                                                "destination", org.hamcrest.Matchers.is("NLRTM")),
                                        org.hamcrest.Matchers.hasProperty(
                                                "packageType", org.hamcrest.Matchers.is("PALLET")),
                                        org.hamcrest.Matchers.hasProperty(
                                                "arrivalDeadline", org.hamcrest.Matchers.is("")))))
                .andExpect(content().string(containsString("見積依頼の作成")))
                .andExpect(content().string(containsString("TR-2026-0001 の輸送条件を引き継ぎました。希望到着期限と必要書類は再入力してください")))
                // 複製は新しい見積依頼の作成なので、送り先は作成のまま（出し直しの版ではない）
                .andExpect(content().string(containsString("action=\"/customer/transport-requests\"")));
    }

    @Test
    void Bolt45_1_他社や存在しない見積依頼の複製は見つからない_US01_AC3() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.empty());

        mockMvc.perform(get("/customer/transport-requests/new").param("copyFrom", "TR-2026-0001"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/customer/transport-requests/new").param("copyFrom", "not-a-number"))
                .andExpect(status().isNotFound());

        then(queryService).should(times(1)).findByNumber(NUMBER, SHIPPER);
    }

    @Test
    void Bolt45_1_複製の指定がなければ通常の作成画面で引き継ぎの案内は出ない() throws Exception {
        mockMvc.perform(get("/customer/transport-requests/new"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("輸送条件を引き継ぎました"))));

        then(queryService).should(never()).findByNumber(any(), any());
    }

    @Test
    void 下書きでも本予約の前でもない見積依頼の編集画面は詳細に戻して理由を示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(booked()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/edit"))
                .andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 版 1 は予約確定済みのため条件を変更できません"))
                .andExpect(flash().attribute("result", nullValue()));
    }

    @Test
    void 出し直すとログインした荷主担当者の企業で再提出し詳細へリダイレクトして新しい版を示す() throws Exception {
        ResubmitTransportRequestCommand expected =
                new ResubmitTransportRequestCommand(NUMBER, SHIPPER, USER, COMPLETE_INPUT);
        given(commandService.resubmit(eq(expected), any())).willReturn(new ResubmissionOutcome.Resubmitted(NUMBER, 2));

        mockMvc.perform(resubmitForm())
                .andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"))
                .andExpect(flash().attribute("result", "TR-2026-0001 版 2 を出し直しました"));

        then(commandService).should().resubmit(eq(expected), any());
    }

    @Test
    void 出し直しの不足はエラー要約で示し編集画面に入力値を残す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(sentBack()));
        given(commandService.resubmit(any(), any()))
                .willReturn(new ResubmissionOutcome.Invalid(
                        new SubmissionViolations(List.of(new Violation(Item.DESTINATION, Reason.MISSING)))));

        mockMvc.perform(resubmitForm("destination", "", "origin", "KRPUS"))
                .andExpect(status().isOk())
                .andExpect(view().name("quotation/transport-requests/new"))
                .andExpect(content().string(containsString("error-summary")))
                .andExpect(content().string(containsString("value=\"KRPUS\"")))
                .andExpect(content().string(containsString("出し直すと版 2 になります")));
    }

    @Test
    void 業務の規則の違反は編集画面にエラー要約で示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(sentBack()));
        given(commandService.resubmit(any(), any()))
                .willReturn(new ResubmissionOutcome.Invalid(
                        new SubmissionViolations(List.of(new Violation(Item.DESTINATION, Reason.SAME_AS_ORIGIN)))));

        mockMvc.perform(resubmitForm("destination", "JPTYO"))
                .andExpect(status().isOk())
                .andExpect(view().name("quotation/transport-requests/new"))
                .andExpect(content().string(containsString("error-summary")));
    }

    @Test
    void 下書きでなくなった見積依頼の出し直しは詳細に戻して理由を示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReview()));
        given(commandService.resubmit(any(), any()))
                .willReturn(new ResubmissionOutcome.Rejected(ResubmissionRejection.NOT_DRAFT));

        mockMvc.perform(resubmitForm())
                .andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 版 1 は審査中のため出し直せません"))
                .andExpect(flash().attribute("result", nullValue()));
    }

    @Test
    void 同時の更新で出し直せなかったら詳細に戻して先に更新されたことを示す() throws Exception {
        given(commandService.resubmit(any(), any())).willReturn(new ResubmissionOutcome.Conflict());

        mockMvc.perform(resubmitForm())
                .andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"))
                .andExpect(flash().attribute("problem", "他の利用者が先に更新しました。内容を確かめてから出し直してください"));
    }

    @Test
    void Bolt62_本予約の前の詳細は条件を変更する入口を示し予約確定済みと差戻しには出さない_US05_AC1() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReview()));
        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("条件を変更する")))
                .andExpect(content().string(containsString("href=\"/customer/transport-requests/TR-2026-0001/edit\"")));

        for (TransportRequest request : List.of(booked(), sentBack())) {
            given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
            mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                    .andExpect(content().string(not(containsString("条件を変更する"))));
        }
    }

    @Test
    void Bolt62_変更の画面は送ると見積りが使えなくなることを送る前に示し見ていた版を持つ_US05_AC1() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(readyToBook()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/edit"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("見積依頼の条件の変更")))
                .andExpect(content()
                        .string(containsString("TR-2026-0001 の条件を変更します。送ると版 2 になり、担当者の審査からやり直します。"
                                + "これまでの見積りと経路の承認は使えなくなります。業務番号は変わりません。")))
                .andExpect(content().string(containsString("条件を変更して送る")))
                .andExpect(content().string(containsString("name=\"baseVersionNo\" value=\"1\"")));
    }

    @Test
    void Bolt62_差戻しの出し直しの画面は見ていた版を持たない() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(sentBack()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/edit"))
                .andExpect(content().string(not(containsString("name=\"baseVersionNo\""))));
    }

    @Test
    void Bolt62_変更を送ると荷主の企業と見ていた版で変更し詳細で新しい版を示す_US05_AC1() throws Exception {
        ReviseTransportRequestCommand expected =
                new ReviseTransportRequestCommand(NUMBER, SHIPPER, USER, 1, COMPLETE_INPUT, List.of());
        given(commandService.revise(eq(expected), any())).willReturn(new RevisionOutcome.Revised(NUMBER, 2));

        mockMvc.perform(resubmitForm("baseVersionNo", "1"))
                .andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"))
                .andExpect(flash().attribute("result", "TR-2026-0001 版 2 の条件を変更しました"));

        then(commandService).should().revise(eq(expected), any());
        then(commandService).should(never()).resubmit(any(), any());
    }

    @Test
    void Bolt62_変更の不足は変更の画面にエラー要約で示し見ていた版を残す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReview()));
        given(commandService.revise(any(), any()))
                .willReturn(new RevisionOutcome.Invalid(
                        new SubmissionViolations(List.of(new Violation(Item.DESTINATION, Reason.SAME_AS_ORIGIN)))));

        mockMvc.perform(resubmitForm("baseVersionNo", "1", "destination", "JPTYO"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("error-summary")))
                .andExpect(content().string(containsString("条件を変更して送る")))
                .andExpect(content().string(containsString("name=\"baseVersionNo\" value=\"1\"")));
    }

    @Test
    void Bolt62_古い版からの変更と変更できない状態は詳細に戻して理由を示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReview()));
        given(commandService.revise(any(), any()))
                .willReturn(new RevisionOutcome.Rejected(RevisionRejection.STALE_VERSION));
        mockMvc.perform(resubmitForm("baseVersionNo", "1"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 は版 1 に変わっています。内容を確かめてから条件を変更してください"));

        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(booked()));
        given(commandService.revise(any(), any()))
                .willReturn(new RevisionOutcome.Rejected(RevisionRejection.NOT_REVISABLE));
        mockMvc.perform(resubmitForm("baseVersionNo", "1"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 版 1 は予約確定済みのため条件を変更できません"));
    }

    @Test
    void Bolt62_同時の更新で変更できなかったら詳細に戻して先に更新されたことを示す() throws Exception {
        String problem = "他の利用者が先に更新しました。内容を確かめてから条件を変更してください";
        given(commandService.revise(any(), any())).willReturn(new RevisionOutcome.Conflict());
        mockMvc.perform(resubmitForm("baseVersionNo", "1")).andExpect(flash().attribute("problem", problem));

        // 見積りを書いた後の輸送要求の競合は、例外のままロールバックされて届く
        org.mockito.BDDMockito.willThrow(new ConcurrentTransportRequestUpdateException(ID, 0L))
                .given(commandService)
                .revise(any(), any());
        mockMvc.perform(resubmitForm("baseVersionNo", "1"))
                .andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"))
                .andExpect(flash().attribute("problem", problem));
    }

    @Test
    void Bolt62_条件の変更で無効の見積りは使えないと示し承認の約束と操作の入口を出さない_US05_AC1() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        Quotation voided = awaitingApproval(request.id());
        voided.approveByShipper(new UserId(UUID.randomUUID()), new UtcInstant(Instant.parse("2026-10-07T06:00:00Z")));
        voided.voidByTermsRevision();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(voided));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("見積 1（無効）")))
                .andExpect(content().string(containsString("輸送条件を変更したため、この見積りは使えません（読み取り専用）。新しい見積りは担当営業が審査の後に用意します。")))
                .andExpect(content().string(not(containsString("担当営業が本予約を確定します"))))
                .andExpect(content().string(not(containsString("見積りに回答する"))))
                .andExpect(content().string(not(containsString("承認へ"))));
    }

    @Test
    void Bolt63_本予約の前の詳細は取下げの入口を示し予約確定済みには出さない_US05_AC2() throws Exception {
        for (TransportRequest request : List.of(underReview(), sentBack(), readyToBook())) {
            given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
            mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                    .andExpect(content()
                            .string(containsString("href=\"/customer/transport-requests/TR-2026-0001/withdrawal\"")))
                    .andExpect(content().string(containsString("この見積依頼を取り下げる")));
        }
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(booked()));
        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(not(containsString("この見積依頼を取り下げる"))));
    }

    @Test
    void Bolt63_取下げの確認の画面は取り消せないことと理由の欄と確認のチェックと見ていた版を持つ_US05_AC2() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(readyToBook()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/withdrawal"))
                .andExpect(status().isOk())
                .andExpect(view().name("quotation/transport-requests/withdrawal"))
                .andExpect(content().string(containsString("取り下げると元に戻せません。これまでの見積りと経路の承認は使えなくなります。")))
                .andExpect(content().string(containsString("取下げの理由（必須。4,000 文字まで）")))
                .andExpect(content().string(containsString("取り下げると取り消せないことを確かめました")))
                .andExpect(content().string(containsString("name=\"baseVersionNo\" value=\"1\"")));
    }

    @Test
    void Bolt63_取り下げられない状態の確認の画面は詳細に戻して理由を示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(booked()));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/withdrawal"))
                .andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 版 1 は予約確定済みのため取り下げられません"));
    }

    @Test
    void Bolt63_確認のチェックがなければ受け付けず理由を残して描き直す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReview()));

        mockMvc.perform(post("/customer/transport-requests/TR-2026-0001/withdrawal")
                        .param("baseVersionNo", "1")
                        .param("reason", "出荷を取りやめた"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("取り消せないことを確かめて、チェックを入れてください")))
                .andExpect(content().string(containsString(">出荷を取りやめた</textarea>")));

        then(commandService).should(never()).withdraw(any(), any());
    }

    @Test
    void Bolt63_取下げを送ると荷主の企業と見ていた版で取り下げ詳細で結果を示す_US05_AC2() throws Exception {
        WithdrawTransportRequestCommand expected =
                new WithdrawTransportRequestCommand(NUMBER, SHIPPER, USER, 1, "出荷を取りやめた");
        given(commandService.withdraw(eq(expected), any())).willReturn(new WithdrawalOutcome.Withdrawn(NUMBER));

        mockMvc.perform(withdrawalForm("出荷を取りやめた"))
                .andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"))
                .andExpect(flash().attribute("result", "TR-2026-0001 を取り下げました"));

        then(commandService).should().withdraw(eq(expected), any());
    }

    @Test
    void Bolt63_理由の誤りは確認の画面に示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReview()));
        given(commandService.withdraw(any(), any()))
                .willReturn(new WithdrawalOutcome.Rejected(WithdrawalRejection.REASON_REQUIRED));
        mockMvc.perform(withdrawalForm(""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("取下げの理由を入力してください")));

        given(commandService.withdraw(any(), any()))
                .willReturn(new WithdrawalOutcome.Rejected(WithdrawalRejection.REASON_TOO_LONG));
        mockMvc.perform(withdrawalForm("長い"))
                .andExpect(content().string(containsString("取下げの理由は 4,000 文字以内で入力してください")));
    }

    @Test
    void Bolt63_古い版と状態の変化と競合は詳細に戻して理由を示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReview()));
        given(commandService.withdraw(any(), any()))
                .willReturn(new WithdrawalOutcome.Rejected(WithdrawalRejection.STALE_VERSION));
        mockMvc.perform(withdrawalForm("理由"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 は版 1 に変わっています。内容を確かめてから取り下げてください"));

        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(booked()));
        given(commandService.withdraw(any(), any()))
                .willReturn(new WithdrawalOutcome.Rejected(WithdrawalRejection.NOT_WITHDRAWABLE));
        mockMvc.perform(withdrawalForm("理由"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 版 1 は予約確定済みのため取り下げられません"));

        String conflict = "他の利用者が先に更新しました。内容を確かめてから取り下げてください";
        given(commandService.withdraw(any(), any())).willReturn(new WithdrawalOutcome.Conflict());
        mockMvc.perform(withdrawalForm("理由")).andExpect(flash().attribute("problem", conflict));
        org.mockito.BDDMockito.willThrow(new ConcurrentTransportRequestUpdateException(ID, 0L))
                .given(commandService)
                .withdraw(any(), any());
        mockMvc.perform(withdrawalForm("理由")).andExpect(flash().attribute("problem", conflict));
    }

    @Test
    void Bolt63_取り下げた見積依頼の詳細は取下げ済みと理由を示し見積りは使えないと示して操作の入口を出さない_US05_AC2() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        Quotation quotation = awaitingApproval(request.id());
        quotation.voidByTermsRevision();
        request.withdraw(1, USER, "出荷を取りやめた", new UtcInstant(Instant.parse("2026-10-07T00:00:00Z")));
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("<dd>取下げ済み</dd>")))
                .andExpect(content().string(containsString("出荷を取りやめた")))
                .andExpect(content().string(containsString("見積依頼を取り下げたため、この見積りは使えません（読み取り専用）。")))
                .andExpect(content().string(not(containsString("輸送条件を変更したため"))))
                .andExpect(content().string(not(containsString("見積りを辞退しました"))))
                .andExpect(content().string(not(containsString("条件を変更する"))))
                .andExpect(content().string(not(containsString("この見積依頼を取り下げる"))));
    }

    private static org.springframework.test.web.servlet.RequestBuilder withdrawalForm(String reason) {
        return post("/customer/transport-requests/TR-2026-0001/withdrawal")
                .param("baseVersionNo", "1")
                .param("reason", reason)
                .param("confirm", "yes");
    }

    @Test
    void 他社や存在しない番号の出し直しは見つからない() throws Exception {
        given(commandService.resubmit(any(), any())).willReturn(new ResubmissionOutcome.NotFound());

        mockMvc.perform(resubmitForm()).andExpect(status().isNotFound());
    }

    private static RequiredDocument invoiceDocument() {
        return new RequiredDocument(
                1,
                DocumentType.COMMERCIAL_INVOICE,
                "送り状 invoice.pdf",
                DocumentMediaType.PDF,
                14,
                "a".repeat(64),
                "quotation/" + ID.value() + "/" + UUID.randomUUID());
    }

    private static TransportRequest underReviewWithInvoice() {
        return TransportRequest.submit(
                ID,
                NUMBER,
                SHIPPER,
                ShipmentTermsFixture.generalCargo().withDocuments(List.of(invoiceDocument())),
                USER,
                new UtcInstant(Instant.parse("2026-10-05T01:00:00Z")));
    }

    @Test
    void ファイルを選んで誤りがあると選び直しを案内し選んでいなければ案内しない() throws Exception {
        byte[] pdf = "%PDF-1.7 test".getBytes(StandardCharsets.US_ASCII);
        MockMultipartHttpServletRequestBuilder withFile = multipart("/customer/transport-requests");
        withFile.file(new MockMultipartFile("commercialInvoice", "invoice.pdf", "application/pdf", pdf));

        mockMvc.perform(completeForm(withFile, "origin", "TYO"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("reselectDocuments", true))
                .andExpect(content().string(containsString("選んだ書類は残っていません。もう一度選んでください。")));
        mockMvc.perform(completeForm("origin", "TYO"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("reselectDocuments", false))
                .andExpect(content().string(not(containsString("選んだ書類は残っていません"))));
    }

    @Test
    void 選んだファイルを種類ごとの添付にして提出し選んでいない欄は無視する() throws Exception {
        byte[] pdf = "%PDF-1.7 test".getBytes(StandardCharsets.US_ASCII);
        SubmitTransportRequestCommand expected = new SubmitTransportRequestCommand(
                SHIPPER,
                USER,
                COMPLETE_INPUT,
                List.of(
                        new RequiredDocumentAttachment(DocumentType.COMMERCIAL_INVOICE, "invoice.pdf", pdf),
                        new RequiredDocumentAttachment(DocumentType.OTHER, "memo.pdf", pdf)));
        given(commandService.submit(expected)).willReturn(SUBMITTED);
        MockMultipartHttpServletRequestBuilder request = multipart("/customer/transport-requests");
        request.file(new MockMultipartFile("commercialInvoice", "invoice.pdf", "application/pdf", pdf));
        request.file(new MockMultipartFile("packingList", "", "application/octet-stream", new byte[0]));
        request.file(new MockMultipartFile("otherDocuments", "memo.pdf", "application/pdf", pdf));

        mockMvc.perform(completeForm(request)).andExpect(redirectedUrl("/customer/transport-requests/TR-2026-0001"));

        then(commandService).should().submit(expected);
    }

    @Test
    void 詳細に現在の版の書類の一覧と取得のリンクを示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReviewWithInvoice()));
        given(queryService.scanStatuses(any())).willReturn(java.util.Map.of(1, DocumentScanStatus.CLEAN));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("商業送り状")))
                .andExpect(content().string(containsString("送り状 invoice.pdf")))
                .andExpect(content().string(containsString("検査済み")))
                .andExpect(content()
                        .string(containsString(
                                "href=\"/customer/transport-requests/TR-2026-0001/versions/1/documents/1\"")));
    }

    @Test
    void 書類はattachmentとnosniffと形式でダウンロードさせる() throws Exception {
        byte[] content = "%PDF-1.7 test".getBytes(StandardCharsets.US_ASCII);
        given(queryService.findDocument(NUMBER, SHIPPER, 1, 1))
                .willReturn(Optional.of(new DocumentOpening.Opened(new DocumentFile(invoiceDocument(), content))));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/versions/1/documents/1"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment;")))
                .andExpect(header().string("Content-Disposition", containsString("filename*=UTF-8''")))
                .andExpect(content().bytes(content));
    }

    @Test
    void 検査中の書類の一覧は開くリンクを出さず状態と案内を示す() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReviewWithInvoice()));
        given(queryService.scanStatuses(any())).willReturn(java.util.Map.of(1, DocumentScanStatus.PENDING));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("検査中")))
                .andExpect(content().string(containsString(DocumentScanStatus.PENDING.guidance())))
                .andExpect(content()
                        .string(not(containsString(
                                "href=\"/customer/transport-requests/TR-2026-0001/versions/1/documents/1\""))));
    }

    @Test
    void 検査の状態が分からない書類は開けない扱いにする() throws Exception {
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(underReviewWithInvoice()));
        given(queryService.scanStatuses(any())).willReturn(java.util.Map.of());

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("検査中")))
                .andExpect(content()
                        .string(not(containsString(
                                "href=\"/customer/transport-requests/TR-2026-0001/versions/1/documents/1\""))));
    }

    @Test
    void 開けない書類の取得は409で案内を返し中身を返さない() throws Exception {
        for (DocumentScanStatus status : DocumentScanStatus.values()) {
            if (status.openable()) {
                continue;
            }
            given(queryService.findDocument(NUMBER, SHIPPER, 1, 1))
                    .willReturn(Optional.of(new DocumentOpening.Unavailable(invoiceDocument(), status)));

            mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/versions/1/documents/1"))
                    .andExpect(status().isConflict())
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(content().string(containsString(status.guidance())));
        }
    }

    @Test
    void 他社やない書類の取得は見つからない() throws Exception {
        given(queryService.findDocument(any(), any(), anyInt(), anyInt())).willReturn(Optional.empty());

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/versions/1/documents/1"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/customer/transport-requests/{id}/versions/1/documents/1", UUID.randomUUID()))
                .andExpect(status().isNotFound());

        then(queryService).should().findDocument(NUMBER, SHIPPER, 1, 1);
    }

    @Test
    void 編集画面に前の版の書類と選んだ種類は差し替え選ばなかった種類は引き継ぐことを示す() throws Exception {
        TransportRequest request = underReviewWithInvoice();
        request.sendBack(1, STAFF, "梱包明細が必要", "梱包明細", new UtcInstant(Instant.parse("2026-10-05T03:00:00Z")));
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001/edit"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("前の版の書類")))
                .andExpect(content().string(containsString("ファイルを選んだ種類は、前の版の書類を差し替えます。選ばなかった種類は引き継ぎます。")))
                .andExpect(content().string(containsString("商業送り状: 送り状 invoice.pdf（1 KB）")))
                .andExpect(content().string(containsString("enctype=\"multipart/form-data\"")));
    }

    @Test
    void 段階入力はJavaScriptがなくても全段階を1画面で示し段階の一覧と次へはJavaScriptが出す() throws Exception {
        String html = mockMvc.perform(get("/customer/transport-requests/new"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(html)
                .contains("<nav id=\"step-nav\" aria-label=\"入力の段階\" hidden>")
                .contains("<p class=\"app-step-actions\" hidden>")
                .contains("id=\"step-terms\"", "id=\"step-cargo\"", "id=\"step-documents\"", "id=\"step-confirm\"")
                .doesNotContainPattern("<section class=\"app-step\"[^>]*hidden");
    }

    // 割り当てた経路が再設計要の見積り（US-07 AC5。Bolt 37e3 の状態の組み合わせの行 1〜3。開発レビューで C-04 を描く層に足した）

    @Test
    void 割り当てた経路が再設計要の荷主承認待ちは承認の入口を出さず担当営業への相談を案内する() throws Exception {
        // 行 1
        TransportRequest request = awaitingApprovalRequest();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER))
                .willReturn(List.of(markedRoute(awaitingApproval(request.id()))));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(not(containsString("見積りと経路を確かめて承認へ"))))
                .andExpect(content().string(containsString("割り当てた経路の見直しが必要になったため、この見積りと経路は承認できません。担当営業にご相談ください。")))
                .andExpect(content().string(not(containsString("見積りと経路を確かめて承認してください。"))))
                .andExpect(content().string(not(containsString("再設計要"))));
    }

    @Test
    void 割り当てた経路が再設計要の承認済みは本予約を確定する旨を出さず担当営業からの連絡を案内する() throws Exception {
        // 行 2
        TransportRequest request = readyToBook();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation quotation = awaitingApproval(request.id());
        quotation.approveByShipper(USER, new UtcInstant(Instant.parse("2026-10-07T06:00:00Z")));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(markedRoute(quotation)));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("2026-10-07 15:00 Asia/Tokyo（UTC+09:00）にこの見積りと経路を承認しました。")))
                .andExpect(content().string(containsString("割り当てた経路の見直しが必要になりました。本予約の扱いは担当営業からご連絡します。")))
                .andExpect(content().string(not(containsString("担当営業が本予約を確定します"))))
                .andExpect(content().string(not(containsString("再設計要"))));
    }

    @Test
    void 割り当てた経路が再設計要でない荷主承認待ちは承認の入口と承認の案内を出す() throws Exception {
        // 行 3（陽性の対照）
        TransportRequest request = awaitingApprovalRequest();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(awaitingApproval(request.id())));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("見積りと経路を確かめて承認へ")))
                .andExpect(content().string(containsString("経路が確定しました。見積りと経路を確かめて承認してください。")))
                .andExpect(content().string(not(containsString("割り当てた経路の見直しが必要"))));
    }

    // 割り当てた経路の最初の区間が出発した見積り（D-88。Bolt 37e4 の状態の組み合わせの行 8・10。T-185）

    @Test
    void 最初の航海が出発した荷主承認待ちは承認の入口を出さず担当営業への相談を案内する() throws Exception {
        // 行 8。テストの時計（2026-10-06T01:00Z）より前に出発した区間
        TransportRequest request = awaitingApprovalRequest();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(departedRoute(request.id())));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(not(containsString("見積りと経路を確かめて承認へ"))))
                .andExpect(content().string(containsString("割り当てた経路の最初の航海がすでに出発したため、この見積りと経路は承認できません。担当営業にご相談ください。")))
                .andExpect(content().string(not(containsString("見積りと経路を確かめて承認してください。"))))
                .andExpect(content().string(not(containsString("区間が出発"))));
    }

    @Test
    void 最初の航海が出発した承認済みは本予約を確定する旨を出さず担当営業からの連絡を案内する() throws Exception {
        // 行 10
        TransportRequest request = readyToBook();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation quotation = departedRoute(request.id());
        // 承認は出発の前（時刻の順: 経路の確定 → 承認 → 出発 → テストの時計）
        quotation.approveByShipper(USER, new UtcInstant(Instant.parse("2026-10-05T08:00:00Z")));
        quotation.clearDomainEvents();
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(quotation));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("にこの見積りと経路を承認しました。")))
                .andExpect(content().string(containsString("割り当てた経路の最初の航海がすでに出発しました。本予約の扱いは担当営業からご連絡します。")))
                .andExpect(content().string(not(containsString("担当営業が本予約を確定します"))));
    }

    @Test
    void 最初の航海が出発した再承認の見積りはもう一度の承認を求めず承認の入口を出さない() throws Exception {
        // 行 9（T-185。古い再承認の案内と「承認いただいた経路のまま…」を出さない）。再見積りで引き継いだ経路の最初の区間が、再提示の後
        // （2026-10-06T00:00Z）でテストの時計（2026-10-06T01:00Z）より前に出発した
        TransportRequest request = readyToBook();
        given(queryService.findByNumber(NUMBER, SHIPPER)).willReturn(Optional.of(request));
        Quotation old = approvedThenExpired(
                request.id(),
                List.of(new AssignedRouteLeg(
                        "V-101",
                        new com.example.cargotracker.shared.domain.Location("JPTYO"),
                        new com.example.cargotracker.shared.domain.Location("NLRTM"),
                        new UtcInstant(Instant.parse("2026-10-06T00:30:00Z")),
                        new UtcInstant(Instant.parse("2026-10-30T00:00:00Z")))));
        Quotation next = represented(requoted(old, QuotationFixture.EXPIRES_AT));
        given(quotationQueryService.findVisible(NUMBER, SHIPPER)).willReturn(List.of(next, old));

        mockMvc.perform(get("/customer/transport-requests/TR-2026-0001"))
                .andExpect(content().string(containsString("割り当てた経路の最初の航海がすでに出発したため、この見積りと経路は承認できません。担当営業にご相談ください。")))
                .andExpect(content().string(not(containsString(REAPPROVAL_GUIDANCE))))
                .andExpect(content().string(not(containsString(REAPPROVAL_NOTICE))))
                .andExpect(content().string(not(containsString("/quotations/2/approval"))));
    }

    /** 荷主承認待ちの見積りで、割り当てた経路の最初の区間がテストの時計（2026-10-06T01:00Z）より前に出発したもの。 */
    private static Quotation departedRoute(TransportRequestId transportRequestId) {
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), transportRequestId, 1, 1);
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-05T04:00:00Z"));
        quotation.calculate(QuotationFixture.completeInput(), at);
        quotation.presentInternally(new UserId(UUID.randomUUID()), at);
        quotation.requestRouteDesign(USER, new UtcInstant(Instant.parse("2026-10-05T05:00:00Z")));
        quotation.assignRoute(
                new com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRoute(
                        "RC-2026-0001",
                        1,
                        new UtcInstant(Instant.parse("2026-10-05T06:00:00Z")),
                        List.of(new com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRouteLeg(
                                "V-101",
                                new com.example.cargotracker.shared.domain.Location("JPTYO"),
                                new com.example.cargotracker.shared.domain.Location("NLRTM"),
                                new UtcInstant(Instant.parse("2026-10-05T12:00:00Z")),
                                new UtcInstant(Instant.parse("2026-10-30T00:00:00Z"))))),
                new UtcInstant(Instant.parse("2026-10-05T06:01:00Z")));
        quotation.clearDomainEvents();
        return quotation;
    }

    private static Quotation markedRoute(Quotation quotation) {
        quotation.markRouteRedesignRequired(
                quotation.assignedRoute().orElseThrow().routingCaseNumber(),
                quotation.assignedRoute().orElseThrow().routeVersionNo(),
                new UtcInstant(Instant.parse("2026-10-07T07:00:00Z")));
        quotation.clearDomainEvents();
        return quotation;
    }
}
