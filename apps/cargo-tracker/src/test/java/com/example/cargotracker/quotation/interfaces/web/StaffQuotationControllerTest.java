package com.example.cargotracker.quotation.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.identity.infrastructure.security.TestActors;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.quotation.application.internal.commands.CalculateQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.PresentQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.RequoteQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commandservices.CalculationOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.PresentationOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.QuotationCommandService;
import com.example.cargotracker.quotation.application.internal.commandservices.RequotationOutcome;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffQuotationQueryService;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestLookup;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestQueryService;
import com.example.cargotracker.quotation.domain.model.aggregates.Quotation;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRoute;
import com.example.cargotracker.quotation.domain.model.valueobjects.Currency;
import com.example.cargotracker.quotation.domain.model.valueobjects.PricingLineInput;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationInput;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationViolations;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationViolations.Item;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationViolations.Reason;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationViolations.Violation;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.shared.acceptance.MutableClock;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// 画面の単体テストはコントローラーの振る舞いだけを見る。認証・認可・CSRF はセキュリティの統合テストで確かめる（Bolt 14）
@WithAuthenticatedActor(Role.SALES)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = StaffQuotationController.class,
        properties = {
            "cargotracker.provisional-consignees.companies[0].id=00000000-0000-0000-0000-000000000201",
            "cargotracker.provisional-consignees.companies[0].name=荷受人 A（仮）"
        })
class StaffQuotationControllerTest {

    private static final TransportRequestNumber NUMBER = new TransportRequestNumber(2026, 1);
    private static final UserId STAFF = TestActors.STAFF_USER;
    private static final TransportRequestId ID =
            new TransportRequestId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
    private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");

    /** 失効の表示を決める固定の時計（見本の有効期限 2099-10-08T09:00:00Z より前）。 */
    private static final Instant NOW = Instant.parse("2026-10-06T01:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ProvisionalConsigneeProperties.class)
    static class Properties {

        @Bean
        MutableClock clock() {
            MutableClock clock = new MutableClock();
            clock.setInstant(NOW);
            return clock;
        }
    }

    @Autowired
    MutableClock clock;

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    QuotationCommandService commandService;

    @MockitoBean
    StaffQuotationQueryService queryService;

    @MockitoBean
    StaffTransportRequestQueryService transportRequestQueryService;

    @MockitoBean
    StaffOutOfScopeResponder outOfScope;

    private static UtcInstant tokyo(String dateTime) {
        return new UtcInstant(LocalDateTime.parse(dateTime).atZone(TOKYO).toInstant());
    }

    /** 見積提示済みの見積依頼（再見積りできる状態）。 */
    private void transportRequestExists() {
        TransportRequest request = submittedRequest();
        request.approve(1, STAFF, "根拠", new UtcInstant(Instant.parse("2026-10-05T03:00:00Z")));
        request.markQuotationPresented(1);
        given(transportRequestQueryService.findByNumber(eq(NUMBER), any()))
                .willReturn(new StaffTransportRequestLookup.Found(request));
    }

    /** 予約待ち（予約確定済みにするなら booked）の見積依頼。 */
    private void readyToBookRequestExists(boolean booked) {
        TransportRequest request = submittedRequest();
        request.approve(1, STAFF, "根拠", new UtcInstant(Instant.parse("2026-10-05T03:00:00Z")));
        request.markQuotationPresented(1);
        request.markRoutingRequested(1);
        request.markAwaitingApproval(1);
        request.markReadyToBook(1);
        if (booked) {
            request.markBooked(1);
        }
        given(transportRequestQueryService.findByNumber(eq(NUMBER), any()))
                .willReturn(new StaffTransportRequestLookup.Found(request));
    }

    private static TransportRequest submittedRequest() {
        return TransportRequest.submit(
                ID,
                NUMBER,
                new CompanyId(UUID.randomUUID()),
                ShipmentTermsFixture.generalCargo(),
                STAFF,
                new UtcInstant(Instant.parse("2026-10-05T01:00:00Z")));
    }

    /** 荷主が承認した見積り 1（経路版 1。有効期限 2099-10-08T09:00:00Z）。 */
    private static Quotation approved() {
        Quotation quotation = presented();
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-06T00:30:00Z"));
        quotation.requestRouteDesign(new UserId(UUID.randomUUID()), at);
        quotation.assignRoute(QuotationFixture.assignedRoute(), at);
        quotation.approveByShipper(new UserId(UUID.randomUUID()), at);
        quotation.clearDomainEvents();
        return quotation;
    }

    private static Quotation pendingApproval() {
        Quotation quotation = Quotation.create(new QuotationId(UUID.randomUUID()), ID, 1, 1);
        quotation.calculate(QuotationFixture.completeInput(), new UtcInstant(Instant.parse("2026-10-05T04:00:00Z")));
        return quotation;
    }

    @Test
    void 作成画面に10行の料金明細の欄と通貨と有効期限と経路方針の欄と対象の版を示す() throws Exception {
        transportRequestExists();

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/new"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("対象: TR-2026-0001 版 1")))
                .andExpect(content().string(containsString("明細 10 の内容")))
                .andExpect(content().string(not(containsString("明細 11 の内容"))))
                .andExpect(content().string(containsString("有効期限（日本時間）")))
                .andExpect(content().string(containsString("概算の到着日時（日本時間）")))
                .andExpect(content().string(containsString("3,200.00 のように 3 桁区切りのカンマを付けてもかまいません")))
                .andExpect(content().string(containsString("id=\"departureAt-hint\">2026-11-02 09:00 の形")))
                .andExpect(content().string(containsString("id=\"arrivalAt-hint\">2026-11-02 09:00 の形")))
                .andExpect(content().string(containsString("詳細な経路は、経路設計者の承認後に確定します。")));
    }

    @Test
    void 金額の3桁区切りのカンマを除いて算出する() throws Exception {
        transportRequestExists();
        QuotationInput expected = new QuotationInput(
                List.of(new PricingLineInput("海上運賃", new BigDecimal("1234567.50"), null)),
                Currency.USD,
                tokyo("2099-10-08T18:00"),
                List.of(),
                tokyo("2099-10-10T09:00"),
                tokyo("2099-10-30T18:00"));
        given(commandService.calculate(eq(new CalculateQuotationCommand(NUMBER, expected)), any()))
                .willReturn(new CalculationOutcome.Calculated(NUMBER, 1));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations")
                        .param("lines[0].description", "海上運賃")
                        .param("lines[0].amount", "1,234,567.50")
                        .param("currency", "USD")
                        .param("expiresAt", "2099-10-08 18:00")
                        .param("via", "")
                        .param("departureAt", "2099-10-10 09:00")
                        .param("arrivalAt", "2099-10-30 18:00"))
                .andExpect(redirectedUrl("/staff/transport-requests/TR-2026-0001/quotations/1"));
    }

    @Test
    void 区切りの位置が3桁ごとでないカンマは形式の誤りにする() throws Exception {
        transportRequestExists();

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations")
                        .param("lines[0].description", "海上運賃")
                        .param("lines[0].amount", "32,00.00")
                        .param("currency", "USD")
                        .param("expiresAt", "2099-10-08 18:00")
                        .param("via", "")
                        .param("departureAt", "2099-10-10 09:00")
                        .param("arrivalAt", "2099-10-30 18:00"))
                .andExpect(model().attributeHasFieldErrors("quotationForm", "lines[0].amount"))
                .andExpect(content().string(containsString(">明細 1 の金額: 数字で入力してください</a>")));
    }

    @Test
    void 作成中か承認待ちか提示済みの見積りがあれば作成画面でなくその見積りへ移す() throws Exception {
        transportRequestExists();
        given(queryService.findActive(eq(NUMBER), any())).willReturn(Optional.of(pendingApproval()));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/new"))
                .andExpect(redirectedUrl("/staff/transport-requests/TR-2026-0001/quotations/1"));
    }

    @Test
    void 入力した明細と日本時間の日時を見積りの入力にして算出し算出した見積りへリダイレクトする() throws Exception {
        transportRequestExists();
        QuotationInput expected = new QuotationInput(
                List.of(new PricingLineInput("海上運賃", new BigDecimal("3200.00"), "年間契約")),
                Currency.USD,
                tokyo("2099-10-08T18:00"),
                List.of(new Location("SGSIN"), new Location("LKCMB")),
                tokyo("2099-10-10T09:00"),
                tokyo("2099-10-30T18:00"));
        given(commandService.calculate(eq(new CalculateQuotationCommand(NUMBER, expected)), any()))
                .willReturn(new CalculationOutcome.Calculated(NUMBER, 1));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations")
                        .param("lines[0].description", "海上運賃")
                        .param("lines[0].amount", "3200.00")
                        .param("lines[0].contractReference", "年間契約")
                        .param("lines[1].description", "")
                        .param("currency", "USD")
                        .param("expiresAt", "2099-10-08 18:00")
                        .param("via", " sgsin, LKCMB ")
                        .param("departureAt", "2099-10-10 09:00")
                        .param("arrivalAt", "2099-10-30 18:00"))
                .andExpect(redirectedUrl("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(flash().attribute("result", "TR-2026-0001 見積 1 を算出しました。内容を確かめて社内承認してください"));
    }

    @Test
    void 形式の誤りはまとめてエラー要約に示し算出しない() throws Exception {
        transportRequestExists();

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations")
                        .param("lines[2].description", "割増")
                        .param("lines[2].amount", "高い")
                        .param("currency", "GBP")
                        .param("expiresAt", "2099/10/08")
                        .param("via", "SG"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors(
                                "quotationForm", "lines[2].amount", "currency", "expiresAt", "via"))
                .andExpect(content().string(containsString(">明細 3 の金額: 数字で入力してください</a>")))
                .andExpect(content().string(containsString(">有効期限: 2026-11-02 09:00 の形（日本時間）で入力してください</a>")))
                .andExpect(content().string(containsString("value=\"2099/10/08\"")));

        then(commandService).should(never()).calculate(any(), any());
    }

    @Test
    void 業務の規則の違反は欄の位置に戻してエラー要約と項目の下に示す() throws Exception {
        transportRequestExists();
        given(commandService.calculate(any(), any()))
                .willReturn(new CalculationOutcome.Invalid(new QuotationViolations(List.of(
                        new Violation(Item.PRICING_LINES, Reason.AMOUNT_NOT_POSITIVE, 1),
                        new Violation(Item.EXPIRES_AT, Reason.NOT_AFTER_CALCULATION)))));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations")
                        .param("lines[4].description", "割増")
                        .param("lines[4].amount", "0")
                        .param("currency", "USD")
                        .param("expiresAt", "2026-10-01 09:00"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("quotationForm", "lines[4].amount", "expiresAt"))
                .andExpect(content().string(containsString(">明細 5 の金額: 0 より大きい値で入力してください</a>")))
                .andExpect(content().string(containsString(">有効期限: いまより後の日時を入力してください</a>")));
    }

    @Test
    void 見積りがすでにあるときはその見積りへ移して理由を示す() throws Exception {
        transportRequestExists();
        given(commandService.calculate(any(), any()))
                .willReturn(new CalculationOutcome.Rejected(QuotationRejection.ALREADY_QUOTED));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations")
                        .param("currency", "USD"))
                .andExpect(redirectedUrl("/staff/transport-requests"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 にはすでに見積りがあります"));
    }

    @Test
    void 経由地のない見積りは直行と示す() throws Exception {
        transportRequestExists();
        QuotationInput complete = QuotationFixture.completeInput();
        Quotation direct = Quotation.create(new QuotationId(UUID.randomUUID()), ID, 1, 1);
        direct.calculate(
                new QuotationInput(
                        complete.lines(),
                        complete.currency(),
                        complete.expiresAt(),
                        List.of(),
                        complete.departureAt(),
                        complete.arrivalAt()),
                new UtcInstant(Instant.parse("2026-10-05T04:00:00Z")));
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(direct));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("直行（経由地なし）")));
    }

    @Test
    void 算出した見積りに料金明細と合計と有効期限と経路方針と提示のボタンを示す() throws Exception {
        transportRequestExists();
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(pendingApproval()));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("見積り TR-2026-0001 見積 1")))
                .andExpect(content().string(containsString("承認待ち")))
                .andExpect(content().string(containsString("3,200.00 USD")))
                .andExpect(content().string(containsString("3,730.00 USD")))
                .andExpect(content()
                        .string(containsString("2099-10-08 18:00 Asia/Tokyo（UTC+09:00）（UTC 2099-10-08 09:00）")))
                .andExpect(content().string(containsString("SGSIN")))
                .andExpect(content().string(containsString("社内承認して提示する")));
    }

    @Test
    void ない見積りは見つからない() throws Exception {
        transportRequestExists();

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/9"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/staff/transport-requests/TR-2026/quotations/new")).andExpect(status().isNotFound());
    }

    @Test
    void 社内承認して提示するとログインした営業担当者で提示し受付一覧に結果を示す() throws Exception {
        transportRequestExists();
        given(commandService.present(eq(new PresentQuotationCommand(NUMBER, 1, STAFF)), any()))
                .willReturn(new PresentationOutcome.Presented(NUMBER, 1));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/presentation"))
                .andExpect(redirectedUrl("/staff/transport-requests"))
                .andExpect(flash().attribute("result", "TR-2026-0001 見積 1 を提示しました"));
    }

    @Test
    void 提示できないときと競合したときは見積りに戻して理由を示す() throws Exception {
        transportRequestExists();
        given(commandService.present(any(), any()))
                .willReturn(new PresentationOutcome.Rejected(QuotationRejection.NOT_PENDING_APPROVAL))
                .willReturn(new PresentationOutcome.Conflict());

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/presentation"))
                .andExpect(redirectedUrl("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は承認待ちでないため提示できません"));
        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/presentation"))
                .andExpect(flash().attribute("problem", "他の利用者が先に更新しました。内容を確かめてください"));
    }

    private static Quotation presented() {
        Quotation quotation = pendingApproval();
        quotation.presentInternally(STAFF, new UtcInstant(Instant.parse("2026-10-05T04:30:00Z")));
        quotation.clearDomainEvents();
        return quotation;
    }

    @Test
    void 提示済みの見積りには再見積りの操作を出し提示の操作は出さない() throws Exception {
        transportRequestExists();
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(presented()));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(content().string(containsString("<dd>提示済み</dd>")))
                .andExpect(content()
                        .string(containsString(
                                "href=\"/staff/transport-requests/TR-2026-0001/quotations/1/requotation\"")))
                .andExpect(content().string(not(containsString("社内承認して提示する</button>"))));
    }

    @Test
    void 有効期限を過ぎた承認待ちの見積りは失効と示し提示の操作を出さず再見積りの操作を出す() throws Exception {
        transportRequestExists();
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(pendingApproval()));
        clock.setInstant(QuotationFixture.EXPIRES_AT.instant());
        try {
            mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                    .andExpect(content().string(containsString("<dd>失効</dd>")))
                    .andExpect(content()
                            .string(containsString(
                                    "有効期限（2099-10-08 18:00 Asia/Tokyo（UTC+09:00）（UTC 2099-10-08 09:00））を過ぎたため、"
                                            + "この見積りは提示できません。再見積りしてください。")))
                    .andExpect(content().string(not(containsString("社内承認して提示する</button>"))))
                    .andExpect(content().string(containsString("/quotations/1/requotation")));
        } finally {
            clock.setInstant(NOW);
        }
    }

    @Test
    void 置換済みの見積りは置換先へのリンクを示し操作を出さない() throws Exception {
        transportRequestExists();
        Quotation old = presented();
        Quotation replacement = Quotation.create(new QuotationId(UUID.randomUUID()), ID, 1, 2);
        replacement.calculate(QuotationFixture.completeInput(), new UtcInstant(NOW));
        old.replaceWith(replacement.id(), new UtcInstant(NOW));
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(old));
        given(queryService.findAll(eq(NUMBER), any())).willReturn(List.of(old, replacement));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(content().string(containsString("<dd>置換済み</dd>")))
                .andExpect(content().string(containsString("見積 2 に置き換えました")))
                .andExpect(content().string(containsString(">TR-2026-0001 見積 2</a>")))
                .andExpect(content().string(not(containsString("/requotation"))))
                .andExpect(content().string(not(containsString("社内承認して提示する</button>"))));
    }

    /** 承認済みの見積り 1 から経路を引き継いで再見積りし、提示した見積り 2（再承認の見積り。有効期限 2100-01-01。D-85。Bolt 35d）。 */
    private static Quotation reapproval() {
        Quotation old = approved();
        QuotationInput input = QuotationFixture.completeInput();
        Quotation next = Quotation.create(new QuotationId(UUID.randomUUID()), ID, 1, 2);
        next.calculate(
                new QuotationInput(
                        input.lines(),
                        input.currency(),
                        new UtcInstant(Instant.parse("2100-01-01T00:00:00Z")),
                        input.via(),
                        input.departureAt(),
                        input.arrivalAt()),
                QuotationFixture.EXPIRES_AT);
        old.requoteInto(next, QuotationFixture.EXPIRES_AT);
        next.presentInternally(STAFF, new UtcInstant(Instant.parse("2099-10-08T10:00:00Z")));
        next.clearDomainEvents();
        return next;
    }

    @Test
    void 再承認の見積りの荷主承認待ちは荷主の再承認を待っていると示し引き継いだ回答時刻で依頼の文を出さない() throws Exception {
        readyToBookRequestExists(false);
        given(queryService.find(eq(NUMBER), eq(2), any())).willReturn(Optional.of(reapproval()));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/2"))
                .andExpect(content().string(containsString("荷主の再承認を待っています（承認済みの経路版と経路方針を引き継いだ見積りです）。この見積りは読み取り専用です。")))
                .andExpect(content().string(not(containsString("に詳細経路設計を依頼しました。"))));
    }

    @Test
    void 再承認の見積りの承認済みは荷主が再承認した日時を示し依頼の文を出さない() throws Exception {
        readyToBookRequestExists(false);
        Quotation quotation = reapproval();
        // 再承認は提示（2099-10-08T10:00:00Z）の後
        quotation.approveByShipper(
                new UserId(UUID.randomUUID()), new UtcInstant(Instant.parse("2099-10-08T10:30:00Z")));
        given(queryService.find(eq(NUMBER), eq(2), any())).willReturn(Optional.of(quotation));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/2"))
                .andExpect(
                        content()
                                .string(
                                        containsString(
                                                "荷主が 2099-10-08 19:30 Asia/Tokyo（UTC+09:00）（UTC 2099-10-08 10:30）に再承認しました（承認済みの経路版と経路方針を引き継いだ見積りです）。この見積りは読み取り専用です。")))
                .andExpect(content().string(not(containsString("に詳細経路設計を依頼しました。"))));
    }

    @Test
    void 荷主が辞退した見積りは辞退の日時と理由と再見積りできない旨を示し期限の文と再見積りの操作を出さない() throws Exception {
        transportRequestExists();
        Quotation quotation = presented();
        quotation.decline(
                new UserId(UUID.randomUUID()), "他社で進めるため", new UtcInstant(Instant.parse("2026-10-06T00:30:00Z")));
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(quotation));
        given(queryService.findAll(eq(NUMBER), any())).willReturn(List.of(quotation));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(content()
                        .string(containsString(
                                "荷主が 2026-10-06 09:30 Asia/Tokyo（UTC+09:00）（UTC 2026-10-06 00:30）に辞退しました（理由: 他社で進めるため）。"
                                        + "この見積りは読み取り専用で、再見積りはできません。")))
                .andExpect(content().string(not(containsString("を過ぎて失効しました"))))
                .andExpect(content().string(not(containsString("/requotation"))));
    }

    @Test
    void Bolt62_条件の変更で無効の見積りは読み取り専用と理由を示し提示と再見積りの操作を出さない_US05_AC1() throws Exception {
        transportRequestExists();
        Quotation quotation = presented();
        quotation.voidByTermsRevision();
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(quotation));
        given(queryService.findAll(eq(NUMBER), any())).willReturn(List.of(quotation));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(content().string(containsString("<dd>無効</dd>")))
                .andExpect(
                        content().string(containsString("荷主が輸送条件を変更したため、この見積りは無効です（読み取り専用）。新しい版を審査してから見積りを作ってください。")))
                .andExpect(content().string(not(containsString("を過ぎて失効しました"))))
                .andExpect(content().string(not(containsString("/requotation"))))
                .andExpect(content().string(not(containsString("/presentation"))));
    }

    @Test
    void Bolt63_取り下げた見積依頼の無効の見積りは取下げを理由に示す_US05_AC2() throws Exception {
        TransportRequest request = submittedRequest();
        request.withdraw(
                1, new UserId(UUID.randomUUID()), "出荷を取りやめた", new UtcInstant(Instant.parse("2026-10-07T00:00:00Z")));
        given(transportRequestQueryService.findByNumber(eq(NUMBER), any()))
                .willReturn(new StaffTransportRequestLookup.Found(request));
        Quotation quotation = presented();
        quotation.voidByTermsRevision();
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(quotation));
        given(queryService.findAll(eq(NUMBER), any())).willReturn(List.of(quotation));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(content().string(containsString("荷主が見積依頼を取り下げたため、この見積りは無効です（読み取り専用）。")))
                .andExpect(content().string(not(containsString("新しい版を審査してから見積りを作ってください"))));
    }

    @Test
    void 詳細設計依頼済みの見積りは読み取り専用と依頼の日時を示し提示と再見積りの操作を出さない() throws Exception {
        transportRequestExists();
        Quotation quotation = presented();
        quotation.requestRouteDesign(
                new UserId(UUID.randomUUID()), new UtcInstant(Instant.parse("2026-10-06T00:30:00Z")));
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(quotation));
        given(queryService.findAll(eq(NUMBER), any())).willReturn(List.of(quotation));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(content().string(containsString("<dd>詳細設計依頼済み</dd>")))
                .andExpect(content()
                        .string(containsString(
                                "荷主が 2026-10-06 09:30 Asia/Tokyo（UTC+09:00）（UTC 2026-10-06 00:30）に詳細経路設計を依頼しました。"
                                        + "この見積りは読み取り専用です。")))
                .andExpect(content().string(not(containsString("/requotation"))))
                .andExpect(content().string(not(containsString("社内承認して提示する</button>"))));
    }

    @Test
    void 経路設計中に有効期限を過ぎた見積りは荷主と経路設計者への連絡を案内し再見積りの操作を出さない() throws Exception {
        transportRequestExists();
        Quotation quotation = presented();
        quotation.requestRouteDesign(
                new UserId(UUID.randomUUID()), new UtcInstant(Instant.parse("2026-10-06T00:30:00Z")));
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(quotation));
        clock.setInstant(QuotationFixture.EXPIRES_AT.instant());
        try {
            mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                    .andExpect(content().string(containsString("<dd>失効</dd>")))
                    .andExpect(content()
                            .string(containsString("荷主が詳細経路設計を依頼済みのため、再見積りはできません。"
                                    + "荷主と経路設計者に連絡し、扱いを決めてください（経路設計の途中の再見積りは今後の更新で入れます）。")))
                    .andExpect(content().string(not(containsString("/requotation"))));
        } finally {
            clock.setInstant(NOW);
        }
    }

    @Test
    void 再見積りの画面は旧版の明細と通貨と経路方針を初期値にし有効期限は空にする() throws Exception {
        transportRequestExists();
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(presented()));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1/requotation"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>再見積り（TR-2026-0001 見積 1 から）</h1>")))
                .andExpect(content()
                        .string(containsString(
                                "action=\"/staff/transport-requests/TR-2026-0001/quotations/1/requotation\"")))
                .andExpect(content().string(containsString("value=\"海上運賃\"")))
                .andExpect(content().string(containsString("value=\"3200.00\"")))
                .andExpect(content().string(containsString("value=\"年間契約 2026-A\"")))
                .andExpect(content().string(containsString("id=\"via\" name=\"via\" type=\"text\" value=\"SGSIN\"")))
                .andExpect(content().string(containsString("value=\"2099-10-10 09:00\"")))
                .andExpect(content()
                        .string(containsString("id=\"expiresAt\" name=\"expiresAt\" type=\"text\" value=\"\"")))
                .andExpect(content().string(containsString("算出すると、見積 1 を新しい見積りに置き換えます（有効期限を過ぎていれば失効として記録します）。")));
    }

    @Test
    void 再見積りして算出すると新しい見積りへ移り結果を示す() throws Exception {
        transportRequestExists();
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Calculated(NUMBER, 2, QuotationStatus.REPLACED));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/requotation")
                        .param("lines[0].description", "海上運賃")
                        .param("lines[0].amount", "3,000.00")
                        .param("currency", "USD")
                        .param("expiresAt", "2099-10-09 18:00")
                        .param("via", "")
                        .param("departureAt", "2099-10-10 09:00")
                        .param("arrivalAt", "2099-10-30 18:00"))
                .andExpect(redirectedUrl("/staff/transport-requests/TR-2026-0001/quotations/2"))
                .andExpect(flash().attribute(
                                "result", "TR-2026-0001 見積 2 を算出しました。見積 1 は新しい見積りに置き換えました。内容を確かめて社内承認してください"));
        then(commandService)
                .should()
                .requote(
                        eq(new RequoteQuotationCommand(
                                NUMBER,
                                1,
                                new QuotationInput(
                                        List.of(new PricingLineInput("海上運賃", new BigDecimal("3000.00"), null)),
                                        Currency.USD,
                                        tokyo("2099-10-09T18:00"),
                                        List.of(),
                                        tokyo("2099-10-10T09:00"),
                                        tokyo("2099-10-30T18:00")))),
                        any());
    }

    @Test
    void 再見積りの入力の誤りは再見積りの画面に戻してエラー要約に示す() throws Exception {
        transportRequestExists();
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Invalid(
                        new QuotationViolations(List.of(new Violation(Item.EXPIRES_AT, Reason.MISSING)))));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/requotation")
                        .param("currency", "USD"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("quotationForm", "expiresAt"))
                .andExpect(content().string(containsString("<h1>再見積り（TR-2026-0001 見積 1 から）</h1>")))
                .andExpect(content()
                        .string(containsString(
                                "action=\"/staff/transport-requests/TR-2026-0001/quotations/1/requotation\"")));
    }

    @Test
    void 再見積りできないときと競合したときは旧版に戻して理由を示す() throws Exception {
        transportRequestExists();
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Rejected(QuotationRejection.REPLACED))
                .willReturn(new RequotationOutcome.Conflict());

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/requotation")
                        .param("lines[0].description", "海上運賃")
                        .param("lines[0].amount", "3000.00")
                        .param("currency", "USD")
                        .param("expiresAt", "2099-10-09 18:00")
                        .param("via", "")
                        .param("departureAt", "2099-10-10 09:00")
                        .param("arrivalAt", "2099-10-30 18:00"))
                .andExpect(redirectedUrl("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は置換済みです。新しい見積りを使ってください"));
        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/requotation")
                        .param("lines[0].description", "海上運賃")
                        .param("lines[0].amount", "3000.00")
                        .param("currency", "USD")
                        .param("expiresAt", "2099-10-09 18:00")
                        .param("via", "")
                        .param("departureAt", "2099-10-10 09:00")
                        .param("arrivalAt", "2099-10-30 18:00"))
                .andExpect(flash().attribute("problem", "他の利用者が先に更新しました。内容を確かめてください"));
    }

    @Test
    void 失効した見積りを提示しようとすると理由と再見積りの案内を示す() throws Exception {
        transportRequestExists();
        given(commandService.present(any(), any()))
                .willReturn(new PresentationOutcome.Rejected(QuotationRejection.EXPIRED));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/presentation"))
                .andExpect(redirectedUrl("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は有効期限を過ぎて失効しています。再見積りしてください"));
    }

    @Test
    void 有効期限を過ぎた提示済みの見積りは使えないと示し再見積りの操作を出す() throws Exception {
        transportRequestExists();
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(presented()));
        clock.setInstant(QuotationFixture.EXPIRES_AT.instant());
        try {
            mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                    .andExpect(content().string(containsString("<dd>失効</dd>")))
                    .andExpect(content().string(containsString("を過ぎたため、この見積りは使えません。再見積りしてください。")))
                    .andExpect(content().string(containsString("/quotations/1/requotation")));
        } finally {
            clock.setInstant(NOW);
        }
    }

    @Test
    void 失効として記録した見積りは読み取り専用と示し最新の見積りへのリンクを出す() throws Exception {
        transportRequestExists();
        Quotation old = presented();
        Quotation latest = Quotation.create(new QuotationId(UUID.randomUUID()), ID, 1, 2);
        latest.calculate(QuotationFixture.completeInput(), new UtcInstant(NOW));
        old.replaceWith(latest.id(), QuotationFixture.EXPIRES_AT);
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(old));
        given(queryService.findAll(eq(NUMBER), any())).willReturn(List.of(old, latest));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(content().string(containsString("<dd>失効</dd>")))
                .andExpect(content().string(containsString("を過ぎて失効しました。この見積りは読み取り専用です。")))
                .andExpect(content().string(containsString("最新の見積り:")))
                .andExpect(content().string(containsString(">TR-2026-0001 見積 2</a>")))
                .andExpect(content().string(not(containsString("/requotation"))));
    }

    @Test
    void 旧版を失効として記録した再見積りはその旨を結果に示す() throws Exception {
        transportRequestExists();
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Calculated(NUMBER, 2, QuotationStatus.EXPIRED));

        mockMvc.perform(requoteForm())
                .andExpect(
                        flash().attribute("result", "TR-2026-0001 見積 2 を算出しました。見積 1 は失効として記録しました。内容を確かめて社内承認してください"));
    }

    @Test
    void 輸送要求の古い版に対する見積りの再見積りは理由を示す() throws Exception {
        transportRequestExists();
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Rejected(QuotationRejection.OUTDATED_VERSION));

        mockMvc.perform(requoteForm())
                .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は輸送要求の古い版に対する見積りのため、再見積りできません"));
    }

    @Test
    void 期限内の承認済みの見積りの再見積りは本予約の確定へ進むよう示す() throws Exception {
        transportRequestExists();
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Rejected(QuotationRejection.APPROVED_AND_STILL_VALID));

        mockMvc.perform(requoteForm())
                .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は荷主が承認済みで、まだ有効期限内です。本予約の確定へ進んでください"));
    }

    @Test
    void 荷主の承認の段階のほかの理由の再見積りは既定の文言で示す() throws Exception {
        transportRequestExists();
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Rejected(QuotationRejection.ALREADY_APPROVED));

        mockMvc.perform(requoteForm())
                .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は荷主の承認の段階にあるため、この操作はできません"));
    }

    // 荷主の承認の後に失効した見積りの再見積り（D-85。Bolt 35c）

    @Test
    void 承認の後に失効した見積りは経路を引き継いで再見積りできると案内し再見積りの操作と確定した経路を示す() throws Exception {
        readyToBookRequestExists(false);
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(approved()));
        clock.setInstant(QuotationFixture.EXPIRES_AT.instant());
        try {
            mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                    .andExpect(content().string(containsString("を過ぎました。承認済みの経路版と経路方針を引き継いで再見積りできます。荷主の再承認が要ります。")))
                    .andExpect(content().string(not(containsString("再見積りはできません"))))
                    .andExpect(content().string(containsString("/quotations/1/requotation")))
                    .andExpect(content().string(containsString("確定した経路（RC-2026-0001 経路版 1）")))
                    // 共通の部品なので社内の S-04 も同じ読み上げの名前（Bolt 37f3 の行 4）
                    .andExpect(content().string(containsString("aria-label=\"確定した経路の航海（RC-2026-0001 経路版 1）\"")));
        } finally {
            clock.setInstant(NOW);
        }
    }

    @Test
    void 期限内の承認済みの見積りは再見積りの操作を出さず開いても本予約の確定へ進むよう示して戻す() throws Exception {
        readyToBookRequestExists(false);
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(approved()));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(content().string(not(containsString("/requotation"))));
        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1/requotation"))
                .andExpect(redirectedUrl("/staff/transport-requests/TR-2026-0001/quotations/1"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は荷主が承認済みで、まだ有効期限内です。本予約の確定へ進んでください"));
    }

    @Test
    void 予約確定済みの見積依頼の失効した承認済みの見積りは再見積りの操作を出さず予約確定済みと示す() throws Exception {
        readyToBookRequestExists(true);
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(approved()));
        clock.setInstant(QuotationFixture.EXPIRES_AT.instant());
        try {
            mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                    .andExpect(content().string(containsString("を過ぎました。TR-2026-0001 見積 1 は本予約を確定済みのため、再見積りできません。")))
                    .andExpect(content().string(not(containsString("/requotation"))));
            mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1/requotation"))
                    .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は本予約を確定済みのため、再見積りできません"));
        } finally {
            clock.setInstant(NOW);
        }
    }

    @Test
    void 経路を持つ見積りの再見積りの画面は経路方針と経路版を読み取り専用で示し経路方針の欄を出さない() throws Exception {
        readyToBookRequestExists(false);
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(approved()));
        clock.setInstant(QuotationFixture.EXPIRES_AT.instant());
        try {
            mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1/requotation"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("承認済みの経路版と経路方針を引き継ぎ、料金と有効期限だけを出し直します。")))
                    .andExpect(content().string(containsString("<dt>主な経由地</dt>")))
                    .andExpect(content().string(containsString("<dd>SGSIN</dd>")))
                    .andExpect(content().string(containsString("確定した経路（RC-2026-0001 経路版 1）")))
                    .andExpect(content().string(not(containsString("id=\"via\""))))
                    .andExpect(content().string(not(containsString("id=\"departureAt\""))))
                    .andExpect(content().string(not(containsString("詳細な経路は、経路設計者の承認後に確定します。"))))
                    .andExpect(content().string(containsString("value=\"海上運賃\"")));
        } finally {
            clock.setInstant(NOW);
        }
    }

    @Test
    void 経路を持つ見積りの再見積りは経路方針を受けずに旧版の経路方針で算出を頼む() throws Exception {
        readyToBookRequestExists(false);
        Quotation old = approved();
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(old));
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Calculated(NUMBER, 2, QuotationStatus.EXPIRED));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/requotation")
                        .param("lines[0].description", "海上運賃")
                        .param("lines[0].amount", "3000.00")
                        .param("currency", "USD")
                        .param("expiresAt", "2099-10-09 18:00")
                        .param("via", "HKHKG")
                        .param("departureAt", "壊れた日時"))
                .andExpect(redirectedUrl("/staff/transport-requests/TR-2026-0001/quotations/2"));
        ArgumentCaptor<RequoteQuotationCommand> command = ArgumentCaptor.forClass(RequoteQuotationCommand.class);
        then(commandService).should().requote(command.capture(), any());
        assertThat(command.getValue().input().via()).containsExactly(new Location("SGSIN"));
        assertThat(command.getValue().input().departureAt())
                .isEqualTo(old.routePolicy().orElseThrow().departureAt());
        assertThat(command.getValue().input().arrivalAt())
                .isEqualTo(old.routePolicy().orElseThrow().arrivalAt());
    }

    @Test
    void 経路を持つ見積りの再見積りの入力の誤りは読み取り専用の経路方針と経路版を残して描き直す() throws Exception {
        readyToBookRequestExists(false);
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(approved()));
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Invalid(
                        new QuotationViolations(List.of(new Violation(Item.EXPIRES_AT, Reason.MISSING)))));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/requotation")
                        .param("lines[0].description", "海上運賃")
                        .param("lines[0].amount", "3000.00")
                        .param("currency", "USD")
                        .param("expiresAt", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<dd>SGSIN</dd>")))
                .andExpect(content().string(containsString("確定した経路（RC-2026-0001 経路版 1）")))
                .andExpect(content().string(not(containsString("id=\"via\""))));
    }

    @Test
    void 予約確定済みの見積依頼の期限内の承認済みの見積りを開いても予約確定済みと示して戻す() throws Exception {
        readyToBookRequestExists(true);
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(approved()));

        mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1/requotation"))
                .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は本予約を確定済みのため、再見積りできません"));
    }

    @Test
    void 経路を持つ見積りの再見積りの形式の誤りも読み取り専用の経路方針と経路版を残して描き直す() throws Exception {
        readyToBookRequestExists(false);
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(approved()));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/requotation")
                        .param("lines[0].description", "海上運賃")
                        .param("lines[0].amount", "高い")
                        .param("currency", "USD")
                        .param("expiresAt", "2099-10-09 18:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<dd>SGSIN</dd>")))
                .andExpect(content().string(containsString("確定した経路（RC-2026-0001 経路版 1）")))
                .andExpect(content().string(not(containsString("id=\"via\""))));
        then(commandService).should(never()).requote(any(), any());
    }

    @Test
    void 経路を持たない見積りの再見積りは入れた経路方針のまま算出を頼む() throws Exception {
        transportRequestExists();
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(presented()));
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Calculated(NUMBER, 2, QuotationStatus.REPLACED));

        mockMvc.perform(post("/staff/transport-requests/TR-2026-0001/quotations/1/requotation")
                        .param("lines[0].description", "海上運賃")
                        .param("lines[0].amount", "3000.00")
                        .param("currency", "USD")
                        .param("expiresAt", "2099-10-09 18:00")
                        .param("via", "HKHKG")
                        .param("departureAt", "2099-10-11 09:00")
                        .param("arrivalAt", "2099-10-31 18:00"))
                .andExpect(redirectedUrl("/staff/transport-requests/TR-2026-0001/quotations/2"));
        ArgumentCaptor<RequoteQuotationCommand> command = ArgumentCaptor.forClass(RequoteQuotationCommand.class);
        then(commandService).should().requote(command.capture(), any());
        assertThat(command.getValue().input().via()).containsExactly(new Location("HKHKG"));
        assertThat(command.getValue().input().departureAt()).isEqualTo(tokyo("2099-10-11T09:00"));
    }

    @Test
    void 再見積りを予約確定済みの理由で受け付けなかったときはその文言を示す() throws Exception {
        transportRequestExists();
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Rejected(QuotationRejection.TRANSPORT_REQUEST_BOOKED));

        mockMvc.perform(requoteForm())
                .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は本予約を確定済みのため、再見積りできません"));
    }

    private static MockHttpServletRequestBuilder requoteForm() {
        return post("/staff/transport-requests/TR-2026-0001/quotations/1/requotation")
                .param("lines[0].description", "海上運賃")
                .param("lines[0].amount", "3000.00")
                .param("currency", "USD")
                .param("expiresAt", "2099-10-09 18:00")
                .param("via", "")
                .param("departureAt", "2099-10-10 09:00")
                .param("arrivalAt", "2099-10-30 18:00");
    }

    // 割り当てた経路が再設計要の見積り（US-07 AC5。Bolt 37e3 の状態の組み合わせの行 10・11）

    @Test
    void 期限内の出発済みの見積りの再見積りは出発済みと新しい見積依頼の案内を示し本予約の確定へ進むよう示さない() throws Exception {
        // Bolt 37e4 の状態の組み合わせの行 14（T-185。古い「本予約の確定へ進んでください」を出さない）。Bolt 38h の状態の組み合わせの行 3（S-04）
        transportRequestExists();
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Rejected(QuotationRejection.ROUTE_ALREADY_DEPARTED));

        mockMvc.perform(requoteForm())
                .andExpect(flash().attribute(
                                "problem",
                                "TR-2026-0001 見積 1 は割り当てた経路の最初の区間が出発済みのため、有効期限まで再見積りできません。荷主に新しい見積依頼を出すよう案内してください。"));
    }

    @Test
    void 期限内の印のある見積りの再見積りは再設計要と経路設計者への再設計の依頼の案内を示す() throws Exception {
        // 行 10。Bolt 38h の状態の組み合わせの行 1（次の行動の句だけを置き換える。Bolt 89 で経路設計者への依頼に変えた。W13 の H-9）
        transportRequestExists();
        given(commandService.requote(any(), any()))
                .willReturn(new RequotationOutcome.Rejected(QuotationRejection.ROUTE_REDESIGN_REQUIRED));

        mockMvc.perform(requoteForm())
                .andExpect(
                        flash().attribute(
                                        "problem",
                                        "TR-2026-0001 見積 1 は割り当てた経路が再設計要のため、有効期限まで再見積りできません。経路設計者に再設計を依頼してください。新しい経路版が確定すると見積りの経路が差し替わるので、新しい見積依頼は不要です。"));
    }

    @Test
    void 印のある荷主承認待ちと承認済みが失効したら再見積りのボタンを残し再設計要のままで荷主は承認できないと案内する() throws Exception {
        // 行 11。Bolt 38h の状態の組み合わせの行 1b（再見積りのボタンは残す。Bolt 37e3 の決定のまま）
        transportRequestExists();
        String notice = "を過ぎました。割り当てた経路が再設計要のため、再見積りしても経路は再設計要のままで、荷主は承認できません。" + "荷主に新しい見積依頼を出すよう案内してください。";
        clock.setInstant(QuotationFixture.EXPIRES_AT.instant());
        try {
            for (Quotation quotation : List.of(marked(awaitingShipperApproval()), marked(approved()))) {
                given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(quotation));

                mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                        .andExpect(content().string(containsString(notice)))
                        .andExpect(content().string(not(containsString("再見積りはできません"))))
                        .andExpect(content().string(not(containsString("荷主の再承認が要ります"))))
                        .andExpect(content().string(not(containsString("経路設計者と扱いを相談"))))
                        .andExpect(content().string(containsString("/quotations/1/requotation")));
            }
        } finally {
            clock.setInstant(NOW);
        }
    }

    @Test
    void 出発済みの承認済みが失効したら再見積りできるが荷主は承認できないと案内し再承認を求めない() throws Exception {
        // Bolt 37e4 の状態の組み合わせの行 6 の出口の案内（新しい見積りも経路を引き継ぎ、出発済みで承認できない）。Bolt 38h の行 3
        readyToBookRequestExists(false);
        Quotation quotation = presented();
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-06T00:30:00Z"));
        quotation.requestRouteDesign(new UserId(UUID.randomUUID()), at);
        quotation.assignRoute(
                new AssignedRoute(
                        "RC-2026-0001",
                        1,
                        at,
                        List.of(new com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRouteLeg(
                                "V-101",
                                new com.example.cargotracker.shared.domain.Location("JPTYO"),
                                new com.example.cargotracker.shared.domain.Location("NLRTM"),
                                new UtcInstant(Instant.parse("2099-10-01T00:00:00Z")),
                                new UtcInstant(Instant.parse("2099-10-30T00:00:00Z"))))),
                at);
        quotation.approveByShipper(new UserId(UUID.randomUUID()), at);
        quotation.clearDomainEvents();
        given(queryService.find(eq(NUMBER), eq(1), any())).willReturn(Optional.of(quotation));
        clock.setInstant(QuotationFixture.EXPIRES_AT.instant());
        try {
            mockMvc.perform(get("/staff/transport-requests/TR-2026-0001/quotations/1"))
                    .andExpect(content()
                            .string(containsString("を過ぎました。割り当てた経路の最初の区間が出発済みのため、経路を引き継いで再見積りしても荷主は承認できません。"
                                    + "荷主に新しい見積依頼を出すよう案内してください。")))
                    .andExpect(content().string(not(containsString("荷主の再承認が要ります"))))
                    .andExpect(content().string(containsString("/quotations/1/requotation")));
        } finally {
            clock.setInstant(NOW);
        }
    }

    private static Quotation awaitingShipperApproval() {
        Quotation quotation = presented();
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-06T00:30:00Z"));
        quotation.requestRouteDesign(new UserId(UUID.randomUUID()), at);
        quotation.assignRoute(QuotationFixture.assignedRoute(), at);
        quotation.clearDomainEvents();
        return quotation;
    }

    private static Quotation marked(Quotation quotation) {
        AssignedRoute route = quotation.assignedRoute().orElseThrow();
        quotation.markRouteRedesignRequired(
                route.routingCaseNumber(),
                route.routeVersionNo(),
                new UtcInstant(Instant.parse("2026-10-07T06:00:00Z")));
        quotation.clearDomainEvents();
        return quotation;
    }
}
