package com.example.cargotracker.booking.interfaces.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.booking.application.internal.commands.ConfirmBookingCommand;
import com.example.cargotracker.booking.application.internal.commandservices.BookingCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.BookingConfirmationOutcome;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationUnavailability;
import com.example.cargotracker.booking.application.internal.queryservices.BookingConfirmationPage;
import com.example.cargotracker.booking.application.internal.queryservices.BookingDetail;
import com.example.cargotracker.booking.application.internal.queryservices.BookingQueryService;
import com.example.cargotracker.booking.application.internal.queryservices.RecentBookings;
import com.example.cargotracker.booking.application.sagas.BookingSagaStatus;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.RouteReassignmentChange;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingCondition;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingTerms;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.identity.infrastructure.security.TestActors;
import com.example.cargotracker.identity.infrastructure.security.WithAuthenticatedActor;
import com.example.cargotracker.shared.domain.CommandId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/**
 * S-09 本予約の確定と S-24 予約の詳細（US-04 AC1〜AC5。Bolt 23b・24・35）。S-09 は画面そのものが確認の領域（BR-13）。開いたときの
 * 判定は参考で、確定の可否は送ったときの照会（commit 時刻）で決まる（ADR-016）。URL に内部の ID を出さない（D-4）。開くたびに
 * コマンド ID を発行し、同じコマンド ID の再送には最初の結果を返す（B-INV-03）。
 */
// 画面の単体テストはコントローラーの振る舞いだけを見る。認証・認可・CSRF はセキュリティの統合テストで確かめる（Bolt 14）
@WithAuthenticatedActor(Role.SALES)
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(controllers = BookingController.class)
class BookingControllerTest {

    private static final String NEW = "/staff/bookings/new?transportRequest=TR-2026-0001&quotation=1";
    private static final String RECEPTION = "/staff/transport-requests";
    private static final String COMMAND_ID = "00000000-0000-0000-0000-0000000000c1";
    private static final String ALREADY_BOOKED = "TR-2026-0001 見積 1 はすでに予約に使われています（追跡番号 CTABCDEFGH2345）。";
    private static final UtcInstant APPROVED_AT = new UtcInstant(Instant.parse("2026-10-04T06:20:00Z"));
    private static final UtcInstant EXPIRES_AT = new UtcInstant(Instant.parse("2099-10-08T09:00:00Z"));

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    BookingCommandService commandService;

    @MockitoBean
    BookingQueryService queryService;

    @MockitoBean
    BookingOutOfScopeResponder outOfScope;

    private static BookingConfirmationPage.Available available(BookingTerms terms) {
        return new BookingConfirmationPage.Available(terms, APPROVED_AT, EXPIRES_AT);
    }

    // S-09 本予約の確定

    @Test
    void 確定条件の見出しに業務ルールの番号を出さない() throws Exception {
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(BookingFixture.terms()));

        mockMvc.perform(get(NEW))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">確定条件</h2>")))
                .andExpect(content().string(not(containsString("BR-01"))));
    }

    @Test
    void 確定の画面に確定条件と開いた時刻での確認であることと確認の領域を示す() throws Exception {
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(BookingFixture.terms()));

        mockMvc.perform(get(NEW))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("本予約の確定 TR-2026-0001 見積 1")))
                .andExpect(content()
                        .string(containsString(
                                "承認済み・有効期限 2099-10-08 18:00 Asia/Tokyo（UTC+09:00）（UTC 2099-10-08 09:00）")))
                .andExpect(content().string(containsString("一般貨物 パレット 10 個 1,200 kg")))
                .andExpect(content()
                        .string(containsString("2026-10-04 15:20 Asia/Tokyo（UTC+09:00）（UTC 2026-10-04 06:20）")))
                .andExpect(content().string(containsString("RC-2026-0001 版 1")))
                .andExpect(content().string(containsString("この表示は開いた時刻での確認です。有効期限の判定は確定の時刻で行い、期限と同時刻以後は確定できません。")))
                .andExpect(content().string(containsString("本予約を確定しますか")))
                .andExpect(content().string(containsString("本予約を確定し、追跡番号を発行します")))
                .andExpect(content().string(containsString("集荷前なら変更・取消しを申請できます</dd>")))
                .andExpect(content().string(not(containsString("申請の画面は準備中"))))
                .andExpect(content().string(containsString("name=\"staffConfirmed\"")))
                .andExpect(content().string(containsString("本予約を確定する")))
                .andExpect(content().string(not(containsString(BookingFixture.QUOTATION.toString()))))
                .andExpect(content().string(not(containsString(BookingFixture.TRANSPORT_REQUEST.toString()))));
    }

    @Test
    void 貨物の要約がない見積りは必須貨物情報が欠けていると示す() throws Exception {
        BookingTerms base = BookingFixture.terms();
        BookingTerms noCargo = new BookingTerms(
                base.transportRequestId(),
                base.transportRequestVersionNo(),
                base.transportRequestNumber(),
                base.quotationId(),
                base.quotationNo(),
                base.shipperCompanyId(),
                base.consigneeCompanyId(),
                base.routingCaseNumber(),
                base.routeVersionNo(),
                base.cargoCategory(),
                " ",
                base.shipperApproverId());
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any())).willReturn(available(noCargo));

        mockMvc.perform(get(NEW)).andExpect(status().isOk()).andExpect(content().string(containsString("貨物の要約がありません")));
    }

    @Test
    void 確定に使えない見積りと確定済みの見積りは開くと受付一覧に戻して理由を示す() throws Exception {
        String subject = "TR-2026-0001 見積 1";
        for (var entry : List.of(
                new Object[] {QuotationUnavailability.EXPIRED, subject + " は有効期限を過ぎたため本予約を確定できません。再見積りが必要です。"},
                new Object[] {
                    QuotationUnavailability.REPLACED, subject + " は新しい見積りに置き換えられたため本予約を確定できません。最新の見積りを確かめてください。"
                },
                new Object[] {QuotationUnavailability.NOT_APPROVED, subject + " は荷主の承認がまだのため本予約を確定できません。"},
                // Bolt 37e4 の状態の組み合わせの行 15。Bolt 38h の状態の組み合わせの行 3（S-09）
                new Object[] {
                    QuotationUnavailability.ROUTE_ALREADY_DEPARTED,
                    subject + " は割り当てた経路の最初の区間が出発済みのため本予約を確定できません。荷主に新しい見積依頼を出すよう案内してください。"
                },
                // Bolt 37e3 の状態の組み合わせの行 9。Bolt 38h の状態の組み合わせの行 1（S-09 から S-02 へ）
                new Object[] {
                    QuotationUnavailability.ROUTE_REDESIGN_REQUIRED,
                    subject + " は割り当てた経路が再設計要のため本予約を確定できません。経路設計者に再設計を依頼してください。新しい経路版が確定すると見積りの経路が差し替わるので、新しい見積依頼は不要です。"
                })) {
            given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                    .willReturn(new BookingConfirmationPage.Unavailable((QuotationUnavailability) entry[0]));

            mockMvc.perform(get(NEW))
                    .andExpect(redirectedUrl(RECEPTION))
                    .andExpect(flash().attribute("problem", entry[1]));
        }
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(new BookingConfirmationPage.AlreadyBooked(BookingFixture.TRACKING_NUMBER));

        mockMvc.perform(get(NEW))
                .andExpect(redirectedUrl(RECEPTION))
                .andExpect(flash().attribute("result", ALREADY_BOOKED))
                .andExpect(flash().attribute("resultLinkHref", "/staff/bookings/CTABCDEFGH2345"))
                .andExpect(flash().attribute("resultLinkLabel", "CTABCDEFGH2345 の予約の詳細を開く"));
    }

    @Test
    void 担当範囲の外の見積りは開くと記録せずに404にする() throws Exception {
        // 行 2b・4b（予約済みでも追跡番号を示さない）
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(new BookingConfirmationPage.OutOfScope());

        mockMvc.perform(get(NEW)).andExpect(status().isNotFound());
        verify(outOfScope, never()).recordAndNotFound(any(), any(), anyInt());
    }

    @Test
    void 担当範囲の外の見積りを送ると確定のサービスを呼ばずに正規の業務番号で記録して404にする() throws Exception {
        // 行 3・4c・5（範囲の判定は決着済み・確定条件の判定より先）。記録の ID は生の入力ではなく照会が返す正規の業務番号
        given(queryService.outOfScopeNumber(eq("tr-2026-0001"), eq(1), any())).willReturn(Optional.of("TR-2026-0001"));
        given(outOfScope.recordAndNotFound(any(), eq("TR-2026-0001"), eq(1)))
                .willReturn(new ResponseStatusException(HttpStatus.NOT_FOUND));

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "tr-2026-0001")
                        .param("quotation", "1"))
                .andExpect(status().isNotFound());
        verify(outOfScope).recordAndNotFound(any(), eq("TR-2026-0001"), eq(1));
        verify(commandService, never()).confirm(any());
    }

    @Test
    void 確定のサービスが担当範囲の外を返したら正規の業務番号で記録して404にする() throws Exception {
        // 先の確かめの後に担当企業が変わったときの守り
        given(commandService.confirm(any())).willReturn(new BookingConfirmationOutcome.OutOfScope("TR-2026-0001", 1));
        given(outOfScope.recordAndNotFound(any(), eq("TR-2026-0001"), eq(1)))
                .willReturn(new ResponseStatusException(HttpStatus.NOT_FOUND));

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "tr-2026-0001")
                        .param("quotation", "1")
                        .param("staffConfirmed", "true"))
                .andExpect(status().isNotFound());
        verify(outOfScope).recordAndNotFound(any(), eq("TR-2026-0001"), eq(1));
    }

    @Test
    void 見つからない見積りは404にする() throws Exception {
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(new BookingConfirmationPage.Unavailable(QuotationUnavailability.NOT_FOUND));

        mockMvc.perform(get(NEW)).andExpect(status().isNotFound());
    }

    @Test
    void 確定すると予約の詳細へ移り追跡番号を示し追跡の開始の状態はお知らせに書かない() throws Exception {
        given(commandService.confirm(any()))
                .willReturn(new BookingConfirmationOutcome.Confirmed(BookingFixture.TRACKING_NUMBER));

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1")
                        .param("staffConfirmed", "true"))
                .andExpect(redirectedUrl("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(flash().attribute("result", "TR-2026-0001 見積 1 で本予約を確定しました。追跡番号は CTABCDEFGH2345 です。"));

        ArgumentCaptor<ConfirmBookingCommand> command = ArgumentCaptor.forClass(ConfirmBookingCommand.class);
        verify(commandService).confirm(command.capture());
        org.assertj.core.api.Assertions.assertThat(command.getValue())
                .extracting(
                        ConfirmBookingCommand::transportRequestNumber,
                        ConfirmBookingCommand::quotationNo,
                        ConfirmBookingCommand::staffConfirmed)
                .containsExactly("TR-2026-0001", 1, true);
        org.assertj.core.api.Assertions.assertThat(command.getValue().operator().userId())
                .isEqualTo(TestActors.STAFF_USER);
        org.assertj.core.api.Assertions.assertThat(command.getValue().commandId())
                .isEqualTo(new CommandId(UUID.fromString(COMMAND_ID)));
    }

    @Test
    void 確定の画面は開くたびに新しいコマンドIDを隠し項目に入れる() throws Exception {
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(BookingFixture.terms()));

        String first = mockMvc.perform(get(NEW)).andReturn().getResponse().getContentAsString();
        String second = mockMvc.perform(get(NEW)).andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(hiddenCommandId(first))
                .isNotNull()
                .isNotEqualTo(hiddenCommandId(second));
    }

    @Test
    void 確定条件が欠けて確定の画面に戻るときは送ったコマンドIDを隠し項目に残す() throws Exception {
        given(commandService.confirm(any()))
                .willReturn(
                        new BookingConfirmationOutcome.MissingConditions(List.of(BookingCondition.STAFF_CONFIRMATION)));
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(BookingFixture.terms()));

        String body = mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        org.assertj.core.api.Assertions.assertThat(hiddenCommandId(body)).isEqualTo(COMMAND_ID);
    }

    @Test
    void 同じコマンドIDで内容が違う確定は受付一覧に戻して開き直しを促す() throws Exception {
        given(commandService.confirm(any())).willReturn(new BookingConfirmationOutcome.CommandConflict());

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1")
                        .param("staffConfirmed", "true"))
                .andExpect(redirectedUrl(RECEPTION))
                .andExpect(flash().attribute(
                                "problem", "TR-2026-0001 見積 1 は確定していません。この操作はすでに別の内容で受け付けています。受付一覧から開き直してください。"));
    }

    @Test
    void コマンドIDが欠けているか形でない送信は400にして確定しない() throws Exception {
        mockMvc.perform(post("/staff/bookings")
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1")
                        .param("staffConfirmed", "true"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", "not-a-uuid")
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1")
                        .param("staffConfirmed", "true"))
                .andExpect(status().isBadRequest());

        verify(commandService, never()).confirm(any());
    }

    private static String hiddenCommandId(String html) {
        Matcher matcher =
                Pattern.compile("name=\"commandId\" value=\"([^\"]+)\"").matcher(html);
        return matcher.find() ? matcher.group(1) : null;
    }

    @Test
    void 契約条件と照合したことを示さずに送ると確定せずにエラー要約で示す() throws Exception {
        given(commandService.confirm(any()))
                .willReturn(
                        new BookingConfirmationOutcome.MissingConditions(List.of(BookingCondition.STAFF_CONFIRMATION)));
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(BookingFixture.terms()));

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("本予約を確定できませんでした")))
                .andExpect(content().string(containsString("href=\"#staffConfirmed\"")))
                .andExpect(content().string(containsString("営業担当者の確認: 契約条件と照合したことを確かめて、チェックを入れてください。")))
                .andExpect(content().string(containsString("aria-describedby=\"staffConfirmed-error\"")))
                .andExpect(content().string(containsString("aria-invalid=\"true\"")));
    }

    private static final String SPECIAL_CARGO = "危険物・冷凍貨物・その他特殊貨物を含む見積りは、MVP の対象外のため本予約を確定できません。手動の窓口で扱ってください。";

    @Test
    void 特殊貨物を含む見積りは開いたときから確定できないと示し確定のボタンを出さない() throws Exception {
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(withCargo(BookingFixture.terms(), "DANGEROUS", "危険物 / パレット × 12")));

        mockMvc.perform(get(NEW))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("本予約を確定できませんでした")))
                // 直す欄がないのでリンクにしない（US-04 AC5、B-INV-04。Bolt 35）
                .andExpect(content().string(containsString("<li>" + SPECIAL_CARGO + "</li>")))
                .andExpect(content().string(not(containsString("本予約を確定しますか"))))
                .andExpect(content().string(not(containsString("本予約を確定する</button>"))))
                .andExpect(content().string(not(containsString("name=\"staffConfirmed\""))))
                .andExpect(content().string(not(containsString("name=\"commandId\""))))
                .andExpect(content().string(not(containsString("下のチェックで示します"))))
                .andExpect(content().string(containsString("確定できないため要りません")))
                .andExpect(content().string(not(containsString("この表示は開いた時刻での確認です。"))));
    }

    @Test
    void 知らない貨物種別の見積りも開いたときから確定できないと示す() throws Exception {
        // 開いたときの判定は確定のときと同じ規則で、知らない値は確定しない側に倒す
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(withCargo(BookingFixture.terms(), "UNKNOWN", "不明 / パレット × 12")));

        mockMvc.perform(get(NEW))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<li>" + SPECIAL_CARGO + "</li>")))
                .andExpect(content().string(not(containsString("本予約を確定する</button>"))));
    }

    @Test
    void 特殊貨物の拒否で送り返されたら照会し直した見積りが一般貨物でも拒否を示す() throws Exception {
        // 表示は拒んだ結果から決め、照会し直した結果だけに頼らない（判定した対象と表示の結び付き。T-150）
        given(commandService.confirm(any())).willReturn(new BookingConfirmationOutcome.SpecialCargo());
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(BookingFixture.terms()));

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1")
                        .param("staffConfirmed", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<li>" + SPECIAL_CARGO + "</li>")))
                .andExpect(content().string(not(containsString("本予約を確定する</button>"))));
    }

    @Test
    void 特殊貨物の拒否で送り返されたら同じ表示で確定のボタンを出さない() throws Exception {
        given(commandService.confirm(any())).willReturn(new BookingConfirmationOutcome.SpecialCargo());
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(withCargo(BookingFixture.terms(), "REEFER", "冷凍 / パレット × 12")));

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1")
                        .param("staffConfirmed", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("本予約を確定できませんでした")))
                .andExpect(content().string(containsString("<li>" + SPECIAL_CARGO + "</li>")))
                .andExpect(content().string(not(containsString("本予約を確定する</button>"))))
                .andExpect(content().string(not(containsString("name=\"staffConfirmed\""))));
    }

    @Test
    void 一般貨物の見積りには特殊貨物の拒否を示さない() throws Exception {
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(BookingFixture.terms()));

        mockMvc.perform(get(NEW))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(SPECIAL_CARGO))))
                .andExpect(content().string(not(containsString("本予約を確定できませんでした"))))
                .andExpect(content().string(containsString("本予約を確定する</button>")))
                .andExpect(content().string(containsString("下のチェックで示します")))
                .andExpect(content().string(containsString("この表示は開いた時刻での確認です。")));
    }

    @Test
    void 貨物の要約と営業担当者の確認が両方欠けて送り返されたら2つの不足条件をまとめて示す() throws Exception {
        // 1 回の送信でまとめて示す（US-04 AC3。Bolt 35）
        given(commandService.confirm(any()))
                .willReturn(new BookingConfirmationOutcome.MissingConditions(
                        List.of(BookingCondition.REQUIRED_CARGO, BookingCondition.STAFF_CONFIRMATION)));
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any()))
                .willReturn(available(withCargo(BookingFixture.terms(), "GENERAL", " ")));

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("必須貨物情報: 貨物の要約がありません。見積依頼の貨物を確かめてください。")))
                .andExpect(content().string(containsString("営業担当者の確認: 契約条件と照合したことを確かめて、チェックを入れてください。")));
    }

    private static BookingTerms withCargo(BookingTerms base, String cargoCategory, String cargoSummary) {
        return new BookingTerms(
                base.transportRequestId(),
                base.transportRequestVersionNo(),
                base.transportRequestNumber(),
                base.quotationId(),
                base.quotationNo(),
                base.shipperCompanyId(),
                base.consigneeCompanyId(),
                base.routingCaseNumber(),
                base.routeVersionNo(),
                cargoCategory,
                cargoSummary,
                base.shipperApproverId());
    }

    @Test
    void 貨物の要約がないまま送ると確定せずにエラー要約で必須貨物情報が欠けていると示す() throws Exception {
        BookingTerms base = BookingFixture.terms();
        BookingTerms noCargo = new BookingTerms(
                base.transportRequestId(),
                base.transportRequestVersionNo(),
                base.transportRequestNumber(),
                base.quotationId(),
                base.quotationNo(),
                base.shipperCompanyId(),
                base.consigneeCompanyId(),
                base.routingCaseNumber(),
                base.routeVersionNo(),
                base.cargoCategory(),
                " ",
                base.shipperApproverId());
        given(commandService.confirm(any()))
                .willReturn(new BookingConfirmationOutcome.MissingConditions(List.of(BookingCondition.REQUIRED_CARGO)));
        given(queryService.confirmation(eq("TR-2026-0001"), eq(1), any())).willReturn(available(noCargo));

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1")
                        .param("staffConfirmed", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("本予約を確定できませんでした")))
                .andExpect(content().string(containsString("必須貨物情報: 貨物の要約がありません。見積依頼の貨物を確かめてください。")))
                .andExpect(content().string(not(containsString("営業担当者の確認: 契約条件と照合したことを"))));
    }

    @Test
    void 送ったときに確定に使えない見積りと確定済みは受付一覧に戻して理由を示す() throws Exception {
        given(commandService.confirm(any())).willReturn(new BookingConfirmationOutcome.Expired());

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1")
                        .param("staffConfirmed", "true"))
                .andExpect(redirectedUrl(RECEPTION))
                .andExpect(flash().attribute("problem", "TR-2026-0001 見積 1 は有効期限を過ぎたため本予約を確定できません。再見積りが必要です。"));

        given(commandService.confirm(any()))
                .willReturn(new BookingConfirmationOutcome.AlreadyBooked(BookingFixture.TRACKING_NUMBER));

        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "TR-2026-0001")
                        .param("quotation", "1")
                        .param("staffConfirmed", "true"))
                .andExpect(redirectedUrl(RECEPTION))
                .andExpect(flash().attribute("result", ALREADY_BOOKED))
                .andExpect(flash().attribute("resultLinkHref", "/staff/bookings/CTABCDEFGH2345"))
                .andExpect(flash().attribute("resultLinkLabel", "CTABCDEFGH2345 の予約の詳細を開く"));
    }

    @Test
    void 業務番号の形でない見積りは見積りの公開APIが見つからないと返すので開いても送っても404にする() throws Exception {
        given(queryService.confirmation(eq("XX"), eq(1), any()))
                .willReturn(new BookingConfirmationPage.Unavailable(QuotationUnavailability.NOT_FOUND));
        given(commandService.confirm(any()))
                .willReturn(new BookingConfirmationOutcome.QuotationUnavailable(QuotationUnavailability.NOT_FOUND));

        mockMvc.perform(get("/staff/bookings/new?transportRequest=XX&quotation=1"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/staff/bookings")
                        .param("commandId", COMMAND_ID)
                        .param("transportRequest", "XX")
                        .param("quotation", "1"))
                .andExpect(status().isNotFound());
        // Bolt 38h の状態の組み合わせの行 10（ない対象は範囲外の試行として記録しない）
        verify(outOfScope, never()).recordAndNotFound(any(), any(), anyInt());
    }

    // S-24 予約の詳細

    /** Bolt 39g2 の行 25。集荷・引渡しの通知で進んだ予約の状態を、状態の欄に既存の表示名で示す。 */
    @ParameterizedTest(name = "{0} は「{1}」")
    @CsvSource({"IN_TRANSIT, AFTER_PICKUP, 輸送中", "COMPLETED, COMPLETED, 輸送完了"})
    void 行25_予約の詳細に輸送中と輸送完了の状態を示す(BookingStatus status, TransportPhase phase, String shown) throws Exception {
        Booking confirmed = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")))
                .booking();
        Booking progressed = Booking.reconstitute(
                confirmed.id(), confirmed.trackingNumber(), status, phase, confirmed.versions(), 1);
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(progressed, BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">" + shown + "</dd>")))
                .andExpect(content().string(not(containsString(">確定済み</dd>"))));
    }

    @Test
    void 再設計の経路版を割り当てた予約の詳細は現在の合意の予約版と新しい経路版と確定時刻を示す_Bolt84_2() throws Exception {
        Booking confirmed = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")))
                .booking();
        Booking reassigned = ((RouteReassignmentChange.Changed) confirmed.reassignRoute(
                        "RC-2026-0001",
                        1,
                        2,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-12T00:00:00Z"))))
                .booking();
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(reassigned, BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("予約版 2")))
                .andExpect(content().string(containsString("RC-2026-0001 版 2")))
                .andExpect(content().string(not(containsString("RC-2026-0001 版 1"))))
                .andExpect(content()
                        .string(containsString("2026-10-12 09:00 Asia/Tokyo（UTC+09:00）（UTC 2026-10-12 00:00）")));
    }

    @Test
    void 予約の詳細に追跡番号と予約版と追跡の開始が処理中であることを示し完了とは示さない() throws Exception {
        Booking booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")))
                .booking();
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(booking, BookingSagaStatus.IN_PROGRESS)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("予約の詳細 CTABCDEFGH2345")))
                .andExpect(content().string(containsString("TR-2026-0001")))
                .andExpect(content().string(containsString("確定済み")))
                .andExpect(content().string(containsString("予約版 1")))
                .andExpect(content()
                        .string(containsString("2026-10-08 09:30 Asia/Tokyo（UTC+09:00）（UTC 2026-10-08 00:30）")))
                .andExpect(content().string(containsString("RC-2026-0001 版 1")))
                .andExpect(content().string(containsString("一般貨物 パレット 10 個 1,200 kg")))
                // 欄の名前「追跡の開始」と重ならないよう「処理中」だけにする（Bolt 25 レビュー U-6。Bolt 25b）
                .andExpect(content().string(containsString(">処理中<")))
                .andExpect(content().string(not(containsString("追跡の開始を待っています"))))
                .andExpect(content().string(containsString("<a href=\"/staff/bookings\">予約一覧</a>")))
                .andExpect(content().string(containsString("<a href=\"/staff/transport-requests\">見積依頼の受付一覧</a>")))
                .andExpect(content().string(containsString("確定時刻")))
                .andExpect(content().string(not(containsString("commit 時刻"))))
                // 自動では変わらないことと、処理中のまま終わらないときの問い合わせ先を示す（Bolt 25 レビュー U-1・U-2）
                .andExpect(content().string(containsString("この画面は自動では変わりません。画面を更新するか、下のリンクから開き直して確かめてください。")))
                .andExpect(content().string(containsString("しばらくしても処理中のままなら、システム管理者にお問い合わせください。")))
                // 更新の操作をブラウザーの機能だけに頼らない（U-3）。案内を「追跡の開始」の欄に結び付ける（U-4）
                .andExpect(content()
                        .string(containsString(
                                "<a href=\"/staff/bookings/CTABCDEFGH2345\">CTABCDEFGH2345 の予約の詳細を開き直す</a>")))
                .andExpect(content().string(containsString("aria-describedby=\"tracking-start-hint\"")))
                .andExpect(content().string(not(containsString(">完了<"))))
                .andExpect(
                        content().string(not(containsString(booking.id().value().toString()))));
    }

    /** 予約サガが完了したら「追跡の開始: 完了」を示し、更新の案内は出さない（ADR-015、T-69。Bolt 25）。 */
    @Test
    void 予約の詳細に追跡の開始が完了したことを示し更新の案内は出さない() throws Exception {
        Booking booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")))
                .booking();
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(booking, BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">完了<")))
                .andExpect(content().string(not(containsString("処理中"))))
                .andExpect(content().string(not(containsString("この画面は自動では変わりません"))))
                .andExpect(content().string(not(containsString("開き直す"))));
    }

    /** 失敗も「処理中」と示すので、更新の案内と問い合わせ先も出す（Bolt 25b レビュー P-3）。 */
    @Test
    void 予約サガが失敗なら追跡の開始を処理中と示し更新の案内を出す() throws Exception {
        Booking booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")))
                .booking();
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(booking, BookingSagaStatus.FAILED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">処理中<")))
                .andExpect(content().string(containsString("しばらくしても処理中のままなら、システム管理者にお問い合わせください。")));
    }

    /** 荷主の変更・取消しの申請は読むだけで示す。承認と却下は Bolt 65（US-05 AC3。Bolt 64）。 */
    @Test
    void 予約の詳細に承認待ちの申請の種類と内容と理由と日時を示し予約の状態は確定済みのままにする() throws Exception {
        Booking booking = ((com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult.Accepted)
                        confirmedBooking()
                                .requestAmendment(
                                        com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind
                                                .CANCELLATION,
                                        "出荷を取りやめた",
                                        UUID.randomUUID(),
                                        new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"))))
                .booking();
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(booking, BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content().string(containsString(">確定済み</dd>")))
                .andExpect(content().string(containsString("変更・取消しの申請")))
                .andExpect(content().string(containsString("申請 1")))
                .andExpect(content().string(containsString(">取消し</dd>")))
                .andExpect(content().string(containsString(">承認待ち</dd>")))
                .andExpect(content().string(containsString(">出荷を取りやめた</dd>")))
                .andExpect(content()
                        .string(containsString("2026-10-09 10:00 Asia/Tokyo（UTC+09:00）（UTC 2026-10-09 01:00）")))
                .andExpect(content().string(not(containsString("申請はありません。"))))
                .andExpect(
                        content()
                                .string(
                                        containsString(
                                                "href=\"/staff/bookings/CTABCDEFGH2345/amendment-requests/1/decision\">申請 1 を判断する</a>")));
    }

    /** 引き継いだ申請は受付番号と有人案件への入口を示し、判断の入口を出さない（US-05 AC6。Bolt 66）。 */
    @Test
    void 予約の詳細は引き継いだ申請の受付番号と有人案件への入口と引き継ぎの日時を示す() throws Exception {
        Booking requested = ((com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult.Accepted)
                        confirmedBooking()
                                .requestAmendment(
                                        com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind
                                                .CANCELLATION,
                                        "出荷を取りやめた",
                                        UUID.randomUUID(),
                                        new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"))))
                .booking();
        Booking handedOver = requested
                .handOver(
                        1,
                        new com.example.cargotracker.booking.domain.model.valueobjects.AmendmentHandover(
                                new UtcInstant(Instant.parse("2026-10-09T02:00:00Z")), "SC-2026-0001"))
                .booking();
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(handedOver, BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content().string(containsString(">有人対応へ引き継ぎ</dd>")))
                .andExpect(
                        content().string(containsString("href=\"/staff/service-cases/SC-2026-0001\">SC-2026-0001</a>")))
                .andExpect(content().string(containsString("引き継ぎの日時")))
                .andExpect(content()
                        .string(containsString("2026-10-09 11:00 Asia/Tokyo（UTC+09:00）（UTC 2026-10-09 02:00）")))
                .andExpect(content().string(not(containsString("判断の理由"))))
                .andExpect(content().string(not(containsString("を判断する</a>"))));
    }

    /** 判断した申請は判断の理由と日時を示し、判断の入口を出さない（US-05 AC5。Bolt 65）。 */
    @Test
    void 予約の詳細は承認した取消しの理由と日時を示し取消済みにする() throws Exception {
        Booking requested = ((com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult.Accepted)
                        confirmedBooking()
                                .requestAmendment(
                                        com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind
                                                .CANCELLATION,
                                        "出荷を取りやめた",
                                        UUID.randomUUID(),
                                        new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"))))
                .booking();
        Booking cancelled = ((com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult.Decided)
                        requested.approveCancellation(
                                1, UUID.randomUUID(), new UtcInstant(Instant.parse("2026-10-09T02:00:00Z")), "荷主の都合"))
                .booking();
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(cancelled, BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345").flashAttr("problem", "申請 1 は判断が済んでいます"))
                .andExpect(content().string(containsString(">取消済み</dd>")))
                .andExpect(content().string(containsString(">承認</dd>")))
                .andExpect(content().string(containsString(">荷主の都合</dd>")))
                .andExpect(content()
                        .string(containsString("2026-10-09 11:00 Asia/Tokyo（UTC+09:00）（UTC 2026-10-09 02:00）")))
                .andExpect(content().string(containsString("申請 1 は判断が済んでいます")))
                .andExpect(content().string(not(containsString("を判断する</a>"))));
    }

    @Test
    void 予約の詳細は申請がなければないことを示す() throws Exception {
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(confirmedBooking(), BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content().string(containsString("申請はありません。")));
    }

    @Test
    void 予約一覧は承認待ちの申請がある予約を示す() throws Exception {
        given(queryService.recent(any()))
                .willReturn(new RecentBookings(
                        List.of(
                                new RecentBookings.Row(
                                        new TrackingNumber("CTABCDEFGH2345"),
                                        "TR-2026-0002",
                                        1,
                                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")),
                                        BookingSagaStatus.COMPLETED,
                                        true),
                                recent(
                                        "CTBCDEFGHJ2345",
                                        "TR-2026-0001",
                                        2,
                                        "2026-10-07T00:30:00Z",
                                        BookingSagaStatus.COMPLETED)),
                        false,
                        50));

        mockMvc.perform(get("/staff/bookings"))
                .andExpect(content().string(containsString("<th scope=\"col\">変更・取消しの申請</th>")))
                .andExpect(content().string(containsString("<td>承認待ち</td>")))
                .andExpect(content().string(containsString("<td>なし</td>")));
    }

    /** 営業が変更中の予約に気づけるように、予約の状態の列で変更中を示す（D-202。Bolt 119）。 */
    @Test
    void 予約一覧は予約の状態の列で変更中の予約を示す() throws Exception {
        given(queryService.recent(any()))
                .willReturn(new RecentBookings(
                        List.of(
                                new RecentBookings.Row(
                                        new TrackingNumber("CTABCDEFGH2345"),
                                        "TR-2026-0002",
                                        1,
                                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")),
                                        BookingSagaStatus.COMPLETED,
                                        false,
                                        false,
                                        BookingStatus.AMENDING),
                                recent(
                                        "CTBCDEFGHJ2345",
                                        "TR-2026-0001",
                                        2,
                                        "2026-10-07T00:30:00Z",
                                        BookingSagaStatus.COMPLETED)),
                        false,
                        50));

        mockMvc.perform(get("/staff/bookings"))
                .andExpect(content().string(containsString("<th scope=\"col\">予約の状態</th>")))
                .andExpect(content().string(containsString("<td>変更中</td>")))
                .andExpect(content().string(containsString("<td>確定済み</td>")))
                .andExpect(content().string(containsString("承認待ちの申請がある予約と変更中の予約が先")));
    }
    /** 変更中の予約は、現在の合意の版と、確定していない版を分けて示し、必要な対応を示す（US-05 AC4。Bolt 65-1）。 */
    @Test
    void 予約の詳細は変更中の予約の合意の版と確定していない版と必要な対応を示す() throws Exception {
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(amending(confirmedBooking()), BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content().string(containsString(">変更中</dd>")))
                .andExpect(content().string(containsString("予約版 1（現在の合意）")))
                .andExpect(content()
                        .string(containsString("2026-10-08 09:30 Asia/Tokyo（UTC+09:00）（UTC 2026-10-08 00:30）")))
                .andExpect(content().string(containsString("予約版 2（変更中）")))
                .andExpect(content().string(containsString("版 2 はまだ確定していません。内容は再見積りと再設計で決まります。")))
                .andExpect(content().string(containsString(">再見積りと荷主の再承認が必要です</li>")))
                .andExpect(content().string(containsString(">経路の再設計が必要です</li>")));
    }

    /** 必要な対応が残る変更中の予約は、残りを示して確定の入口を出さない（US-05 AC4。Bolt 99-1）。 */
    @Test
    void 予約の詳細は変更中の予約の残りの対応を示し確定の入口を出さない() throws Exception {
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(amending(confirmedBooking()), BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content().string(containsString("変更の確定")))
                .andExpect(content().string(containsString("確定するには、次の対応が済んでいる必要があります。")))
                .andExpect(content().string(containsString(">経路の再設計の確定</li>")))
                .andExpect(content().string(containsString(">料金の再見積りと荷主の再承認</li>")))
                .andExpect(content().string(not(containsString("変更を確定する"))));
    }

    /** 経路の再設計が確定した変更中の予約は、確定の入口を出す。期待版は予約の版（B-INV-09）。 */
    @Test
    void 予約の詳細は経路の再設計が済んだ変更中の予約に確定の入口を出す() throws Exception {
        Booking amending = amending(confirmedBooking(), false, true);
        Booking assigned = ((com.example.cargotracker.booking.domain.model.aggregates.RouteReassignmentChange.Changed)
                        amending.reassignRoute(
                                BookingFixture.terms().routingCaseNumber(),
                                BookingFixture.terms().routeVersionNo(),
                                BookingFixture.terms().routeVersionNo() + 1,
                                UUID.randomUUID(),
                                new UtcInstant(Instant.parse("2026-10-12T00:00:00Z"))))
                .booking();
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(assigned, BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content().string(containsString("必要な対応は済んでいます。")))
                .andExpect(content()
                        .string(containsString("action=\"/staff/bookings/CTABCDEFGH2345/amendment-confirmation\"")))
                .andExpect(content()
                        .string(containsString(
                                "name=\"expectedVersion\" value=\"" + assigned.aggregateVersion() + "\"")))
                .andExpect(content().string(containsString(">変更を確定する</button>")));
    }

    /** 変更中の予約は、対応が残っていても取りやめの入口を出す（US-05 AC4。Bolt 101-1）。期待版は予約の版（B-INV-09）。 */
    @Test
    void 予約の詳細は変更中の予約に取りやめの入口を出す() throws Exception {
        Booking amending = amending(confirmedBooking());
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(amending, BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content()
                        .string(containsString("action=\"/staff/bookings/CTABCDEFGH2345/amendment-cancellation\"")))
                .andExpect(content()
                        .string(containsString(
                                "name=\"expectedVersion\" value=\"" + amending.aggregateVersion() + "\"")))
                .andExpect(content().string(containsString(">変更を取りやめる</button>")))
                .andExpect(content().string(containsString("name=\"confirm\"")))
                .andExpect(content().string(containsString("取りやめると取り消せないことを確かめました")));
    }

    @Test
    void 予約の詳細は変更中でない予約に取りやめの入口を出さない() throws Exception {
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(confirmedBooking(), BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content().string(not(containsString("変更を取りやめる"))));
    }

    /** 変更中に集荷・引渡しが登録されたら、確定または取りやめを促す警告を示す（US-05 AC4。Bolt 101-2、CP-5）。 */
    @Test
    void 予約の詳細は変更中に集荷が登録されたら確定か取りやめを促す() throws Exception {
        Booking pickedUp = ((com.example.cargotracker.booking.domain.model.aggregates.TransportPhaseChange.Changed)
                        amending(confirmedBooking()).recordPickup())
                .booking();
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(pickedUp, BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content().string(containsString("変更中に集荷が登録されました。変更を確定または取りやめてください")));
    }

    @Test
    void 予約の詳細は変更中に引渡しが登録されたら確定か取りやめを促す() throws Exception {
        Booking delivered = ((com.example.cargotracker.booking.domain.model.aggregates.TransportPhaseChange.Changed)
                        amending(confirmedBooking()).recordDelivery())
                .booking();
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(delivered, BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content().string(containsString("変更中に引渡しが登録されました。変更を確定または取りやめてください")));
    }

    @Test
    void 予約の詳細は変更中に集荷がなければ警告を示さない() throws Exception {
        given(queryService.detail(eq(BookingFixture.TRACKING_NUMBER), any()))
                .willReturn(Optional.of(new BookingDetail(amending(confirmedBooking()), BookingSagaStatus.COMPLETED)));

        mockMvc.perform(get("/staff/bookings/CTABCDEFGH2345"))
                .andExpect(content().string(not(containsString("変更中に集荷が登録されました"))))
                .andExpect(content().string(not(containsString("変更中に引渡しが登録されました"))));
    }

    private static Booking amending(Booking confirmed) {
        return amending(confirmed, true, true);
    }

    private static Booking amending(Booking confirmed, boolean price, boolean route) {
        Booking requested = ((com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult.Accepted)
                        confirmed.requestAmendment(
                                com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind.CHANGE,
                                "揚地を変えたい",
                                UUID.randomUUID(),
                                new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"))))
                .booking();
        return ((com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult.Decided)
                        requested.approveChange(
                                1,
                                UUID.randomUUID(),
                                new UtcInstant(Instant.parse("2026-10-09T02:00:00Z")),
                                "受ける",
                                new com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact(
                                        price, route)))
                .booking();
    }

    private static Booking confirmedBooking() {
        return Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")))
                .booking();
    }

    /** S-10 予約一覧の最小の表示（Bolt 25b）。確定時刻の新しい順で、追跡番号から S-24 を開ける。 */
    @Test
    void 予約一覧に追跡番号と見積りと確定時刻と追跡の開始を新しい順に示す() throws Exception {
        given(queryService.recent(any()))
                .willReturn(new RecentBookings(
                        List.of(
                                recent(
                                        "CTABCDEFGH2345",
                                        "TR-2026-0002",
                                        1,
                                        "2026-10-08T00:30:00Z",
                                        BookingSagaStatus.COMPLETED),
                                recent(
                                        "CTBCDEFGHJ2345",
                                        "TR-2026-0001",
                                        2,
                                        "2026-10-07T00:30:00Z",
                                        BookingSagaStatus.IN_PROGRESS)),
                        false,
                        50));

        String html = mockMvc.perform(get("/staff/bookings"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>予約一覧</h1>")))
                .andExpect(content().string(containsString("確定した予約（承認待ちの申請がある予約と変更中の予約が先。それぞれ確定時刻の新しい順）")))
                .andExpect(content()
                        .string(containsString("<a href=\"/staff/bookings/CTABCDEFGH2345\">CTABCDEFGH2345</a>")))
                .andExpect(content().string(containsString("TR-2026-0002 見積 1")))
                .andExpect(content()
                        .string(containsString("2026-10-08 09:30 Asia/Tokyo（UTC+09:00）（UTC 2026-10-08 00:30）")))
                .andExpect(content().string(containsString(">完了<")))
                .andExpect(content().string(containsString(">処理中<")))
                .andExpect(content().string(not(containsString("件だけを示しています"))))
                .andExpect(content().string(not(containsString("確定した予約はまだありません"))))
                .andReturn()
                .getResponse()
                .getContentAsString();
        org.assertj.core.api.Assertions.assertThat(html.indexOf("CTABCDEFGH2345"))
                .isLessThan(html.indexOf("CTBCDEFGHJ2345"));
    }

    @Test
    void 予約がなければその旨を示す() throws Exception {
        given(queryService.recent(any())).willReturn(new RecentBookings(List.of(), false, 50));

        mockMvc.perform(get("/staff/bookings"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("確定した予約はまだありません。")))
                .andExpect(content().string(containsString("の「予約の確定待ち」から確定できます。")))
                .andExpect(content().string(not(containsString("<table"))));
    }

    @Test
    void 上限を超えたら50件だけを示していることを示す() throws Exception {
        given(queryService.recent(any()))
                .willReturn(new RecentBookings(
                        List.of(recent(
                                "CTABCDEFGH2345",
                                "TR-2026-0001",
                                1,
                                "2026-10-08T00:30:00Z",
                                BookingSagaStatus.IN_PROGRESS)),
                        true,
                        50));

        mockMvc.perform(get("/staff/bookings"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">50 件だけを示しています。</p>")));
    }

    /** 追跡の開始の表示は UI 設計の共通部品「処理中表示」にそろえる。失敗は処理中のまま示す（Bolt 25b の確認ポイント 6。T-57）。 */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "IN_PROGRESS, 処理中",
        "COMPLETED, 完了",
        "FAILED, 処理中",
        "NEEDS_HUMAN, 有人確認要（担当者が確認します）"
    })
    void 予約一覧の追跡の開始は予約サガの状態ごとに処理中表示の言葉で示す(BookingSagaStatus status, String label) throws Exception {
        given(queryService.recent(any()))
                .willReturn(new RecentBookings(
                        List.of(recent("CTABCDEFGH2345", "TR-2026-0001", 1, "2026-10-08T00:30:00Z", status)),
                        false,
                        50));

        mockMvc.perform(get("/staff/bookings"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">" + label + "<")));
    }

    private static RecentBookings.Row recent(
            String trackingNumber,
            String transportRequestNumber,
            int quotationNo,
            String committedAt,
            BookingSagaStatus status) {
        return new RecentBookings.Row(
                new TrackingNumber(trackingNumber),
                transportRequestNumber,
                quotationNo,
                new UtcInstant(Instant.parse(committedAt)),
                status);
    }

    @Test
    void ない追跡番号と追跡番号の形でない番号は404にする() throws Exception {
        given(queryService.detail(eq(new TrackingNumber("CTZZZZZZZZZZZZ")), any()))
                .willReturn(Optional.empty());

        mockMvc.perform(get("/staff/bookings/CTZZZZZZZZZZZZ")).andExpect(status().isNotFound());
        mockMvc.perform(get("/staff/bookings/XX")).andExpect(status().isNotFound());
    }
}
