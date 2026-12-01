package com.example.cargotracker.tracking.interfaces.web;

import static com.example.cargotracker.identity.IdentityLogins.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.identity.AdministrationFixtures;
import com.example.cargotracker.identity.IdentityIntegrationTest;
import com.example.cargotracker.identity.IdentityLogins;
import com.example.cargotracker.identity.domain.model.aggregates.Company;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyRepository;
import com.example.cargotracker.identity.domain.model.aggregates.TotpCodeGenerator;
import com.example.cargotracker.identity.domain.model.aggregates.TotpCredential;
import com.example.cargotracker.identity.domain.model.aggregates.TotpCredentialRepository;
import com.example.cargotracker.identity.domain.model.aggregates.User;
import com.example.cargotracker.identity.domain.model.aggregates.UserRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.CompanyKind;
import com.example.cargotracker.identity.domain.model.valueobjects.EmailAddress;
import com.example.cargotracker.identity.domain.model.valueobjects.UserStatus;
import com.example.cargotracker.identity.infrastructure.crypto.AesGcmSecretCipher;
import com.example.cargotracker.shared.acceptance.MutableClock;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.application.internal.commandservices.ServiceCaseAuthorization;
import com.example.cargotracker.tracking.domain.model.TrackingFixture;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 追跡の社内の画面の担当範囲の統合テスト（Bolt 38g。US-16 AC4、IA-INV-02・IA-INV-08、SEC-12、ADR-019）。本物のフィルターの連なりと
 * PostgreSQL の上で、追跡管理者の 4 つの入口を追跡記録の荷主企業で絞り、範囲外の GET は 404 で記録せず、範囲外のマイルストーンの登録の POST は
 * 値の誤り（型の誤りを含む。束縛の誤りは BindingResult が受ける）によらず 404 で担当範囲の外の試行を 1 行残すことを確かめる。38f の
 * {@code StaffAssignedScopeSecurityIntegrationTest} と同じ構成にし、Spring の文脈を増やさない（#50）。共有の表は対象の追跡番号と操作者で
 * 絞る（T-113）。
 */
@IdentityIntegrationTest
class TrackingAssignedScopeSecurityIntegrationTest {

    private static final byte[] TOTP_SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final String RECORDS_URL = "/staff/tracking-records";
    private static final String SERVICE_CASES_URL = "/staff/service-cases";
    private static final String NO_ASSIGNED_COMPANIES = "担当企業がまだないので、表示できる追跡記録はありません。システム管理者に担当企業の割り当てを頼んでください。";
    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final Random RANDOM = new Random();
    /** テストの時刻（38f と同じ。置かないと TOTP の刻みが 0 になる）。追跡の開始は 2099 年（一覧の先頭に出す）。 */
    private static final Instant NOW = Instant.parse("2026-11-09T00:00:00Z");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Clock clock;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    CompanyRepository companies;

    @Autowired
    UserRepository users;

    @Autowired
    TotpCredentialRepository totpCredentials;

    @Autowired
    TotpCodeGenerator totpCodes;

    @Autowired
    AesGcmSecretCipher cipher;

    @Autowired
    TrackingRecordRepository trackingRecords;

    private Company operator;
    private CompanyId shipperA;
    private CompanyId shipperB;
    /** 最後に作った追跡管理者（監査の件数を操作者で絞る。T-113）。 */
    private UserId lastManager;

    @BeforeEach
    void 企業を用意する() {
        ((MutableClock) clock).setInstant(NOW);
        operator = Company.of(new CompanyId(UUID.randomUUID()), "A 社", CompanyKind.OPERATOR, true);
        companies.add(operator);
        shipperA = new CompanyId(UUID.randomUUID());
        shipperB = new CompanyId(UUID.randomUUID());
    }

    @Test
    void 追跡一覧には担当企業の追跡記録だけが出る() throws Exception {
        // 行 1c
        String inScope = started(shipperA);
        String outOfScope = started(shipperB);
        Cookie session = login(manager(shipperA));

        assertThat(body(session, RECORDS_URL)).contains(inScope).doesNotContain(outOfScope);
    }

    // --- Bolt 40-10: カスタマーサポートの照会のみ（US-11 AC1・AC3。台帳 D-159 の拡張ではなく S-11・S-12 の閲覧） ---

    @Test
    void カスタマーサポートは担当企業の追跡一覧と詳細を見られ範囲の外は404() throws Exception {
        String inScope = started(shipperA);
        String outOfScope = started(shipperB);
        Cookie session = login(staffWith(Role.CUSTOMER_SUPPORT, shipperA));

        assertThat(body(session, RECORDS_URL)).contains(inScope).doesNotContain(outOfScope);
        assertThat(body(session, RECORDS_URL + "/" + inScope)).contains("この画面は照会のみです。");
        mvc.perform(get(RECORDS_URL + "/" + outOfScope).cookie(session)).andExpect(status().isNotFound());
    }

    @Test
    void カスタマーサポートは実績の登録の画面と登録と採用ができない() throws Exception {
        String inScope = started(shipperA);
        Cookie session = login(staffWith(Role.CUSTOMER_SUPPORT, shipperA));

        mvc.perform(get(RECORDS_URL + "/" + inScope + "/milestones/new").cookie(session))
                .andExpect(status().isForbidden());
        mvc.perform(register(inScope, Map.of()).cookie(session)).andExpect(status().isForbidden());
        mvc.perform(post(RECORDS_URL + "/" + inScope + "/milestones/1/adopt")
                        .param("expectedVersion", "0")
                        .with(csrf())
                        .cookie(session))
                .andExpect(status().isForbidden());
    }

    // --- Bolt 73: 実績の訂正の登録は追跡管理者だけ（US-13。CP-73-3） ---

    @Test
    void 追跡管理者のほかの役割は訂正の入力と確認と登録ができず訂正は書かれない() throws Exception {
        String inScope = started(shipperA);
        String corrections = RECORDS_URL + "/" + inScope + "/milestones/1/corrections";
        for (Role role : List.of(Role.CUSTOMER_SUPPORT, Role.SALES, Role.ROUTE_DESIGNER, Role.SHIPPER)) {
            Cookie session = login(staffWith(role, shipperA));

            mvc.perform(get(corrections + "/new").cookie(session)).andExpect(status().isForbidden());
            for (String url : List.of(corrections + "/confirm", corrections)) {
                mvc.perform(post(url).param("expectedVersion", "0").with(csrf()).cookie(session))
                        .andExpect(status().isForbidden());
            }
        }

        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM tracking.correction WHERE tracking_number = ?", Integer.class, inScope))
                .isZero();
    }

    @Test
    void 担当範囲の外の追跡管理者には訂正の画面も404() throws Exception {
        String outOfScope = started(shipperB);
        Cookie session = login(manager(shipperA));

        mvc.perform(get(RECORDS_URL + "/" + outOfScope + "/milestones/1/corrections/new")
                        .cookie(session))
                .andExpect(status().isNotFound());
        mvc.perform(post(RECORDS_URL + "/" + outOfScope + "/milestones/1/corrections")
                        .param("expectedVersion", "0")
                        .with(csrf())
                        .cookie(session))
                .andExpect(status().isNotFound());
    }

    // --- Bolt 75: 下書きの修正は追跡管理者だけ ---

    @Test
    void 追跡管理者のほかの役割は下書きの修正の画面と修正ができない() throws Exception {
        String inScope = started(shipperA);
        String revision = RECORDS_URL + "/" + inScope + "/milestones/1/revision";
        for (Role role : List.of(Role.CUSTOMER_SUPPORT, Role.SALES, Role.ROUTE_DESIGNER, Role.SHIPPER)) {
            Cookie session = login(staffWith(role, shipperA));

            mvc.perform(get(revision).cookie(session)).andExpect(status().isForbidden());
            mvc.perform(post(revision)
                            .param("expectedVersion", "0")
                            .with(csrf())
                            .cookie(session))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void 担当範囲の外の追跡管理者には下書きの修正の画面と修正も404() throws Exception {
        String outOfScope = started(shipperB);
        Cookie session = login(manager(shipperA));
        String revision = RECORDS_URL + "/" + outOfScope + "/milestones/1/revision";

        mvc.perform(get(revision).cookie(session)).andExpect(status().isNotFound());
        mvc.perform(post(revision).param("expectedVersion", "0").with(csrf()).cookie(session))
                .andExpect(status().isNotFound());
    }

    // --- Bolt 74: 訂正の承認は追跡管理者だけ ---

    @Test
    void 追跡管理者のほかの役割は訂正の承認の画面と承認ができない() throws Exception {
        String inScope = started(shipperA);
        String correction = RECORDS_URL + "/" + inScope + "/corrections/1";
        for (Role role : List.of(Role.CUSTOMER_SUPPORT, Role.SALES, Role.SHIPPER)) {
            Cookie session = login(staffWith(role, shipperA));

            mvc.perform(get(correction).cookie(session)).andExpect(status().isForbidden());
            for (String action : List.of("/approval", "/rejection")) {
                mvc.perform(post(correction + action)
                                .param("expectedVersion", "0")
                                .with(csrf())
                                .cookie(session))
                        .andExpect(status().isForbidden());
            }
        }
    }

    // --- Bolt 40-11: 有人案件の一覧（S-14）・詳細と受領（S-15）は社内の運用役割だけ（台帳 D-159） ---

    /**
     * 有人案件の URL の規則（{@code SecurityConfiguration}）と、サービスの認可の集合（{@code ServiceCaseAuthorization.canOperate}）が、すべての役割で
     * 一致する（週全体レビュー D。2 か所に同じ集合を書いているので、片方だけに役割を足すとここで落ちる）。
     */
    @Test
    void 有人案件のURLの規則とサービスの認可の集合はすべての役割で一致する() throws Exception {
        for (Role role : Role.values()) {
            Cookie session = login(staffWith(role, shipperA));
            AuthenticatedActor actor = new AuthenticatedActor(
                    new UserId(UUID.randomUUID()), operator.id(), Set.of(role), "確認", "A 社", Set.of());
            boolean permitted = ServiceCaseAuthorization.canOperate(actor);

            mvc.perform(get(SERVICE_CASES_URL).cookie(session))
                    .andExpect(permitted ? status().isOk() : status().isForbidden());
        }
    }

    @Test
    void 社内の運用役割は有人案件の一覧を開ける() throws Exception {
        for (Role role : List.of(
                Role.CUSTOMER_SUPPORT, Role.SALES, Role.ROUTE_DESIGNER, Role.TRACKING_MANAGER, Role.DATA_STEWARD)) {
            Cookie session = login(staffWith(role, shipperA));

            assertThat(body(session, SERVICE_CASES_URL)).as(role.name()).contains("有人案件");
        }
    }

    @Test
    void 運用役割でない社内の役割と荷主担当者は有人案件の一覧と詳細と受領が403() throws Exception {
        for (Role role : List.of(Role.SYSTEM_ADMIN, Role.AUDITOR, Role.SHIPPER)) {
            Cookie session = login(staffWith(role, shipperA));

            mvc.perform(get(SERVICE_CASES_URL).cookie(session)).andExpect(status().isForbidden());
            mvc.perform(get(SERVICE_CASES_URL + "/SC-2026-0001").cookie(session))
                    .andExpect(status().isForbidden());
            mvc.perform(post(SERVICE_CASES_URL + "/SC-2026-0001/receive")
                            .with(csrf())
                            .cookie(session))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void 照会の記録_S23_はカスタマーサポートだけ() throws Exception {
        // Bolt 40-15
        Cookie support = login(staffWith(Role.CUSTOMER_SUPPORT, shipperA));

        assertThat(body(support, "/staff/inquiries/new")).contains("照会の記録");
        for (Role role :
                List.of(Role.SALES, Role.ROUTE_DESIGNER, Role.TRACKING_MANAGER, Role.DATA_STEWARD, Role.SYSTEM_ADMIN)) {
            Cookie other = login(staffWith(role, shipperA));

            mvc.perform(get("/staff/inquiries/new").cookie(other)).andExpect(status().isForbidden());
            mvc.perform(post("/staff/inquiries").with(csrf()).cookie(other)).andExpect(status().isForbidden());
        }
    }

    @Test
    void ない案件の詳細と知らない絞り込みは404() throws Exception {
        Cookie session = login(staffWith(Role.CUSTOMER_SUPPORT, shipperA));

        mvc.perform(get(SERVICE_CASES_URL + "/SC-2026-9999").cookie(session)).andExpect(status().isNotFound());
        mvc.perform(get(SERVICE_CASES_URL).param("filter", "unknown").cookie(session))
                .andExpect(status().isNotFound());
    }

    @Test
    void 範囲の外の追跡記録だけなら追跡一覧に出ない() throws Exception {
        // 行 1d
        String outOfScope = started(shipperB);
        Cookie session = login(manager(shipperA));

        assertThat(body(session, RECORDS_URL)).doesNotContain(outOfScope).doesNotContain(NO_ASSIGNED_COMPANIES);
    }

    @Test
    void 範囲の外の追跡の詳細と登録の画面は404で記録しない() throws Exception {
        // 行 2b
        String outOfScope = started(shipperB);
        Cookie session = login(manager(shipperA));

        mvc.perform(get(RECORDS_URL + "/" + outOfScope).cookie(session)).andExpect(status().isNotFound());
        mvc.perform(get(RECORDS_URL + "/" + outOfScope + "/milestones/new").cookie(session))
                .andExpect(status().isNotFound());

        assertThat(deniedOf(outOfScope)).isZero();
    }

    @Test
    void 範囲の外のマイルストーンの登録は404で試行を1行記録し登録しない() throws Exception {
        // 行 3b
        String outOfScope = started(shipperB);
        Cookie session = login(manager(shipperA));

        mvc.perform(register(outOfScope, Map.of()).cookie(session)).andExpect(status().isNotFound());

        assertThat(deniedOf(outOfScope)).isOne();
        assertThat(milestonesOf(outOfScope)).isZero();
    }

    static Stream<Map<String, String>> 範囲の外で値が誤っている登録() {
        // 行 4（日時の形の誤り、数でない版、古い版）
        return Stream.of(
                Map.of("occurredAt", "2026/11/01"), Map.of("expectedVersion", "abc"), Map.of("expectedVersion", "7"));
    }

    @ParameterizedTest
    @MethodSource("範囲の外で値が誤っている登録")
    void 範囲の外では値の誤りより先に404で記録する(Map<String, String> overrides) throws Exception {
        // 行 4（T-211。範囲の確かめは入力の変換より前）
        String outOfScope = started(shipperB);
        Cookie session = login(manager(shipperA));

        mvc.perform(register(outOfScope, overrides).cookie(session)).andExpect(status().isNotFound());

        assertThat(deniedOf(outOfScope)).isOne();
    }

    @Test
    void 範囲の中の追跡記録は今のまま開けてマイルストーンを登録できる() throws Exception {
        // 行 5b
        String inScope = started(shipperA);
        Cookie session = login(manager(shipperA));

        assertThat(body(session, RECORDS_URL + "/" + inScope)).contains(inScope);
        assertThat(body(session, RECORDS_URL + "/" + inScope + "/milestones/new"))
                .contains(inScope);
        mvc.perform(register(inScope, Map.of()).cookie(session)).andExpect(status().is3xxRedirection());

        assertThat(milestonesOf(inScope)).isOne();
        assertThat(deniedOf(inScope)).isZero();
    }

    @Test
    void 担当企業がない追跡管理者は一覧が空で案内が出て詳細は404で登録は404で記録する() throws Exception {
        // 行 6
        String trackingRecord = started(shipperA);
        Cookie session = login(manager());

        assertThat(body(session, RECORDS_URL)).doesNotContain(trackingRecord).contains(NO_ASSIGNED_COMPANIES);
        mvc.perform(get(RECORDS_URL + "/" + trackingRecord).cookie(session)).andExpect(status().isNotFound());
        assertThat(deniedOf(trackingRecord)).isZero();
        mvc.perform(register(trackingRecord, Map.of()).cookie(session)).andExpect(status().isNotFound());
        assertThat(deniedOf(trackingRecord)).isOne();
    }

    @Test
    void ない追跡記録のマイルストーンの登録は404で記録しない() throws Exception {
        // Bolt 38h の状態の組み合わせの行 10（H-5。保存しない追跡番号）
        String missing = "CT" + "Z".repeat(12);
        Cookie session = login(manager(shipperA));

        mvc.perform(register(missing, Map.of()).cookie(session)).andExpect(status().isNotFound());

        assertThat(deniedOf(missing)).isZero();
    }

    @Test
    void 割り当てを足すと次のrequestから担当範囲の中になる() throws Exception {
        // Bolt 38h の状態の組み合わせの行 11（同じ session）
        String trackingRecord = started(shipperA);
        Cookie session = login(manager());
        assertThat(body(session, RECORDS_URL)).doesNotContain(trackingRecord).contains(NO_ASSIGNED_COMPANIES);

        AdministrationFixtures.assignCompany(jdbc, lastManager, shipperA);

        assertThat(body(session, RECORDS_URL)).contains(trackingRecord).doesNotContain(NO_ASSIGNED_COMPANIES);
        assertThat(body(session, RECORDS_URL + "/" + trackingRecord)).contains(trackingRecord);
    }

    @Test
    void 割り当てを外すと次のrequestから担当範囲の外になる() throws Exception {
        // Bolt 38h の状態の組み合わせの行 12
        String trackingRecord = started(shipperA);
        Cookie session = login(manager(shipperA));
        assertThat(body(session, RECORDS_URL)).contains(trackingRecord);

        jdbc.update("DELETE FROM identity.user_assignment WHERE user_id = ?", lastManager.value());

        assertThat(body(session, RECORDS_URL)).doesNotContain(trackingRecord).contains(NO_ASSIGNED_COMPANIES);
        mvc.perform(get(RECORDS_URL + "/" + trackingRecord).cookie(session)).andExpect(status().isNotFound());
    }

    private String manager(CompanyId... assigned) {
        return staffWith(Role.TRACKING_MANAGER, assigned);
    }

    private String staffWith(Role role, CompanyId... assigned) {
        String email = "tracking-scope-test-" + UUID.randomUUID() + "@example.com";
        UserId userId = new UserId(UUID.randomUUID());
        lastManager = userId;
        users.add(User.of(
                userId,
                operator.id(),
                EmailAddress.of(email),
                "追跡 管理",
                passwordEncoder.encode(PASSWORD),
                UserStatus.ACTIVE,
                Set.of(role)));
        totpCredentials.add(TotpCredential.enroll(
                userId, cipher.encrypt(TOTP_SECRET.clone(), userId), new UtcInstant(clock.instant())));
        for (CompanyId company : assigned) {
            AdministrationFixtures.assignCompany(jdbc, userId, company);
        }
        return email;
    }

    private Cookie login(String email) throws Exception {
        return new IdentityLogins(mvc, jdbc, totpCredentials, totpCodes, clock).login(email);
    }

    /** 荷主企業の追跡を開始した追跡記録を、予約の確定と DE-07 の処理を通さずに保存する（テストの準備）。 */
    private String started(CompanyId shipper) {
        StringBuilder value = new StringBuilder("CT");
        for (int i = 0; i < 12; i++) {
            value.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        TrackingRecord trackingRecord = TrackingRecord.start(
                        new TrackingNumber(value.toString()),
                        UUID.randomUUID(),
                        shipper,
                        new CompanyId(UUID.randomUUID()),
                        TrackingFixture.schedule(),
                        new UtcInstant(Instant.parse("2099-01-01T00:00:00Z")))
                .trackingRecord();
        trackingRecords.save(trackingRecord);
        return trackingRecord.trackingNumber().value();
    }

    /** 正しい入力のうち、指定した項目だけを置き換えて送る。 */
    private static MockHttpServletRequestBuilder register(String trackingNumber, Map<String, String> overrides) {
        MockHttpServletRequestBuilder request =
                post(RECORDS_URL + "/" + trackingNumber + "/milestones").with(csrf());
        Map<String, String> values = new java.util.LinkedHashMap<>(Map.of(
                "kind", "PICKUP",
                "location", "JPTYO",
                "occurredAt", "2026-11-08 11:30",
                "sourceKind", "FIELD_RECORD",
                "sourceReference", "F-" + UUID.randomUUID(),
                "expectedVersion", "0"));
        values.putAll(overrides);
        values.forEach(request::param);
        return request;
    }

    private int deniedOf(String trackingNumber) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM identity.audit_record WHERE action = 'ASSIGNED_SCOPE_DENIED'"
                        + " AND target_type = 'TRACKING_RECORD' AND target_id = ? AND actor_user_id = ?",
                Integer.class,
                trackingNumber,
                lastManager.value());
    }

    private int milestonesOf(String trackingNumber) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM tracking.milestone WHERE tracking_number = ?", Integer.class, trackingNumber);
    }

    private String body(Cookie session, String url) throws Exception {
        return mvc.perform(get(url).cookie(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }
}
