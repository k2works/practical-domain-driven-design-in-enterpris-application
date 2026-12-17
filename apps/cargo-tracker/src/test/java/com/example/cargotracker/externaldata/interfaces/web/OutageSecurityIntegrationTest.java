package com.example.cargotracker.externaldata.interfaces.web;

import static com.example.cargotracker.identity.IdentityLogins.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.externaldata.application.internal.commandservices.OutageService;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationService;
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
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * S-18 連携停止と手動情報のセキュリティの統合テスト（Bolt 77、US-15 AC1、CP-77-4）。PostgreSQL の上で、{@code /staff/external-data/outages}
 * はデータ責任者だけが開けること（ほかの 7 つの役割は 403、未ログインはログインへ）、CSRF のトークンのない送信で記録しないこと（サービスの spy の呼び出しの記録）、
 * 画面の POST から DB まで（開始・手動情報・復旧。記録した人と時刻が残ること）を確かめる。コミットした行は共有の DB に残るので、提供元の名前に UUID を含めた
 * 自分の情報源で絞り、承認済みのまま残さない。
 */
@IdentityIntegrationTest
class OutageSecurityIntegrationTest {

    private static final byte[] TOTP_SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final Instant NOW = Instant.parse("2026-12-02T03:00:00Z");
    private static final String LIST_URL = "/staff/external-data/outages";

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

    @MockitoSpyBean
    OutageService outageService;

    @MockitoSpyBean
    ReconciliationService reconciliationService;

    private Company operator;
    private Company shipper;
    private UUID sourceId;
    private UUID stewardId;

    @BeforeEach
    void 承認済みの情報源を用意する() {
        ((MutableClock) clock).setInstant(NOW);
        operator = Company.of(new CompanyId(UUID.randomUUID()), "A 社", CompanyKind.OPERATOR, true);
        companies.add(operator);
        shipper = Company.of(new CompanyId(UUID.randomUUID()), "荷主 A", CompanyKind.SHIPPER, true);
        companies.add(shipper);
        sourceId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO external_data.data_source (id, provider, record_type, approval_status, version)"
                        + " VALUES (?, ?, 'MILESTONE', 'APPROVED', 0)",
                sourceId,
                "停止の提供元-" + UUID.randomUUID());
    }

    /** 続いている停止を残さず、情報源を承認済みのまま残さない（手動情報は追記専用なので消さない）。 */
    @AfterEach
    void 情報源を承認済みのまま残さない() {
        jdbc.update(
                "UPDATE external_data.outage SET ended_at = ?, ended_by = started_by"
                        + " WHERE data_source_id = ? AND ended_at IS NULL",
                java.sql.Timestamp.from(NOW),
                sourceId);
        jdbc.update("UPDATE external_data.data_source SET approval_status = 'SUSPENDED' WHERE id = ?", sourceId);
    }

    @Test
    void データ責任者は一覧と開始と手動情報と復旧を記録できて記録した人と時刻が残る() throws Exception {
        Cookie session = login(user(Set.of(Role.DATA_STEWARD)));

        mvc.perform(get(LIST_URL).cookie(session)).andExpect(status().isOk());
        String detailUrl = mvc.perform(post(LIST_URL)
                        .cookie(session)
                        .with(csrf())
                        .param("dataSourceId", sourceId.toString())
                        .param("startedAt", "2026-12-02 10:00"))
                .andExpect(status().is3xxRedirection())
                .andReturn()
                .getResponse()
                .getRedirectedUrl();
        assertThat(detailUrl).matches(LIST_URL + "/[0-9a-f-]{36}");
        UUID outageId = UUID.fromString(detailUrl.substring(LIST_URL.length() + 1));
        assertThat(jdbc.queryForObject(
                        "SELECT started_by FROM external_data.outage WHERE id = ?", UUID.class, outageId))
                .isEqualTo(stewardId);

        mvc.perform(get(detailUrl).cookie(session)).andExpect(status().isOk());
        mvc.perform(post(detailUrl + "/manual-entries")
                        .cookie(session)
                        .with(csrf())
                        .param("targetType", "VOYAGE")
                        .param("targetKey", "V2026-001")
                        .param("valueSummary", "JPTYO を出港")
                        .param("sourceRef", "電話"))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM external_data.manual_entry"
                                + " WHERE outage_id = ? AND entered_by = ? AND provisional AND source_ref = '電話'",
                        Integer.class,
                        outageId,
                        stewardId))
                .isEqualTo(1);

        mvc.perform(post(detailUrl + "/end").cookie(session).with(csrf()).param("endedAt", "2026-12-02 11:00"))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.queryForObject("SELECT ended_by FROM external_data.outage WHERE id = ?", UUID.class, outageId))
                .isEqualTo(stewardId);
        // 終わった停止には登録できない（サービスの断りが画面の誤りになる）
        mvc.perform(post(detailUrl + "/manual-entries")
                        .cookie(session)
                        .with(csrf())
                        .param("targetType", "VOYAGE")
                        .param("targetKey", "V2026-002")
                        .param("valueSummary", "内容")
                        .param("sourceRef", "電話"))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM external_data.manual_entry WHERE outage_id = ?", Integer.class, outageId))
                .isEqualTo(1);
    }

    @Test
    void データ責任者は終わった停止の復旧照合を始めて作り直せるが続いている停止には始められない() throws Exception {
        Cookie session = login(user(Set.of(Role.DATA_STEWARD)));
        String detailUrl = mvc.perform(post(LIST_URL)
                        .cookie(session)
                        .with(csrf())
                        .param("dataSourceId", sourceId.toString())
                        .param("startedAt", "2026-12-02 10:00"))
                .andReturn()
                .getResponse()
                .getRedirectedUrl();
        UUID outageId = UUID.fromString(detailUrl.substring(LIST_URL.length() + 1));

        // 続いている停止は、画面の誤りになり、照合は作られない
        mvc.perform(post(detailUrl + "/reconciliation")
                        .cookie(session)
                        .with(csrf())
                        .param("expectedCount", "0"))
                .andExpect(status().isOk());
        assertThat(reconciliationCount(outageId)).isZero();

        mvc.perform(post(detailUrl + "/end").cookie(session).with(csrf()).param("endedAt", "2026-12-02 11:00"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(post(detailUrl + "/reconciliation")
                        .cookie(session)
                        .with(csrf())
                        .param("expectedCount", "x"))
                .andExpect(status().isOk());
        assertThat(reconciliationCount(outageId)).isZero();

        mvc.perform(post(detailUrl + "/reconciliation")
                        .cookie(session)
                        .with(csrf())
                        .param("expectedCount", "5"))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.queryForObject(
                        "SELECT started_by FROM external_data.recovery_reconciliation WHERE outage_id = ?",
                        UUID.class,
                        outageId))
                .isEqualTo(stewardId);

        // 照合中は期待する件数を入れ直して作り直せる（停止期間ごとに 1 つのまま）
        mvc.perform(post(detailUrl + "/reconciliation")
                        .cookie(session)
                        .with(csrf())
                        .param("expectedCount", "7"))
                .andExpect(status().is3xxRedirection());
        assertThat(reconciliationCount(outageId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT expected_count FROM external_data.recovery_reconciliation WHERE outage_id = ?",
                        Integer.class,
                        outageId))
                .isEqualTo(7);
        mvc.perform(get(detailUrl).cookie(session)).andExpect(status().isOk());
    }

    @Test
    void データ責任者は差異に対応を記録し条件が揃ってから復旧照合を完了できる() throws Exception {
        Cookie session = login(user(Set.of(Role.DATA_STEWARD)));
        String detailUrl = mvc.perform(post(LIST_URL)
                        .cookie(session)
                        .with(csrf())
                        .param("dataSourceId", sourceId.toString())
                        .param("startedAt", "2026-12-02 10:00"))
                .andReturn()
                .getResponse()
                .getRedirectedUrl();
        UUID outageId = UUID.fromString(detailUrl.substring(LIST_URL.length() + 1));
        mvc.perform(post(detailUrl + "/manual-entries")
                        .cookie(session)
                        .with(csrf())
                        .param("targetType", "VOYAGE")
                        .param("targetKey", "V2026-001")
                        .param("valueSummary", "JPTYO を出港")
                        .param("sourceRef", "電話"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post(detailUrl + "/end").cookie(session).with(csrf()).param("endedAt", "2026-12-02 11:00"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post(detailUrl + "/reconciliation")
                        .cookie(session)
                        .with(csrf())
                        .param("expectedCount", "0"))
                .andExpect(status().is3xxRedirection());

        // 未対応の差異があるうちは完了できない
        mvc.perform(post(detailUrl + "/reconciliation/completion")
                        .cookie(session)
                        .with(csrf()))
                .andExpect(status().isOk());
        assertThat(reconciliationStatus(outageId)).isEqualTo("IN_PROGRESS");
        // 対応の記録が空のときは断る
        mvc.perform(post(detailUrl + "/reconciliation/discrepancies/1/resolution")
                        .cookie(session)
                        .with(csrf())
                        .param("resolution", " "))
                .andExpect(status().isOk());

        mvc.perform(post(detailUrl + "/reconciliation/discrepancies/1/resolution")
                        .cookie(session)
                        .with(csrf())
                        .param("resolution", "提供元に電話で確認した"))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.queryForObject(
                        "SELECT resolved_by FROM external_data.reconciliation_discrepancy d"
                                + " JOIN external_data.recovery_reconciliation r ON r.id = d.reconciliation_id"
                                + " WHERE r.outage_id = ? AND d.discrepancy_no = 1",
                        UUID.class,
                        outageId))
                .isEqualTo(stewardId);

        // 差異の確認が始まった後は作り直せない
        mvc.perform(post(detailUrl + "/reconciliation")
                        .cookie(session)
                        .with(csrf())
                        .param("expectedCount", "5"))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject(
                        "SELECT expected_count FROM external_data.recovery_reconciliation WHERE outage_id = ?",
                        Integer.class,
                        outageId))
                .isZero();

        mvc.perform(post(detailUrl + "/reconciliation/completion")
                        .cookie(session)
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(reconciliationStatus(outageId)).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject(
                        "SELECT confirmed_by FROM external_data.recovery_reconciliation WHERE outage_id = ?",
                        UUID.class,
                        outageId))
                .isEqualTo(stewardId);
        mvc.perform(get(detailUrl).cookie(session)).andExpect(status().isOk());
    }

    private String reconciliationStatus(UUID outageId) {
        return jdbc.queryForObject(
                "SELECT status FROM external_data.recovery_reconciliation WHERE outage_id = ?", String.class, outageId);
    }

    private int reconciliationCount(UUID outageId) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM external_data.recovery_reconciliation WHERE outage_id = ?",
                Integer.class,
                outageId);
    }

    @Test
    void 同じ情報源の続いている停止は2件にならない() throws Exception {
        Cookie session = login(user(Set.of(Role.DATA_STEWARD)));
        MvcResult first = mvc.perform(post(LIST_URL)
                        .cookie(session)
                        .with(csrf())
                        .param("dataSourceId", sourceId.toString())
                        .param("startedAt", "2026-12-02 10:00"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        mvc.perform(post(LIST_URL)
                        .cookie(session)
                        .with(csrf())
                        .param("dataSourceId", sourceId.toString())
                        .param("startedAt", "2026-12-02 10:30"))
                .andExpect(status().isOk());

        assertThat(first.getResponse().getRedirectedUrl()).startsWith(LIST_URL + "/");
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM external_data.outage WHERE data_source_id = ?", Integer.class, sourceId))
                .isEqualTo(1);
    }

    @Test
    void ほかの7つの役割は403になり記録しない() throws Exception {
        String detailUrl = LIST_URL + "/" + UUID.randomUUID();
        for (Role role : EnumSet.complementOf(EnumSet.of(Role.DATA_STEWARD))) {
            Cookie session = login(user(Set.of(role)));

            mvc.perform(get(LIST_URL).cookie(session)).andExpect(status().isForbidden());
            mvc.perform(post(LIST_URL)
                            .cookie(session)
                            .with(csrf())
                            .param("dataSourceId", sourceId.toString())
                            .param("startedAt", "2026-12-02 10:00"))
                    .andExpect(status().isForbidden());
            mvc.perform(get(detailUrl).cookie(session)).andExpect(status().isForbidden());
            mvc.perform(post(detailUrl + "/manual-entries")
                            .cookie(session)
                            .with(csrf())
                            .param("targetType", "VOYAGE"))
                    .andExpect(status().isForbidden());
            mvc.perform(post(detailUrl + "/end").cookie(session).with(csrf()).param("endedAt", "2026-12-02 11:00"))
                    .andExpect(status().isForbidden());
            mvc.perform(post(detailUrl + "/reconciliation")
                            .cookie(session)
                            .with(csrf())
                            .param("expectedCount", "0"))
                    .andExpect(status().isForbidden());
            mvc.perform(post(detailUrl + "/reconciliation/discrepancies/1/resolution")
                            .cookie(session)
                            .with(csrf())
                            .param("resolution", "対応"))
                    .andExpect(status().isForbidden());
            mvc.perform(post(detailUrl + "/reconciliation/completion")
                            .cookie(session)
                            .with(csrf()))
                    .andExpect(status().isForbidden());
        }
        verify(reconciliationService, never()).start(any(), any());
        verify(reconciliationService, never()).resolve(any(), any());
        verify(reconciliationService, never()).complete(any(), any());
        verify(outageService, never()).start(any(), any());
        verify(outageService, never()).end(any(), any());
        verify(outageService, never()).registerManualEntry(any(), any());
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM external_data.outage WHERE data_source_id = ?", Integer.class, sourceId))
                .isZero();
    }

    @Test
    void 未ログインはログインへ移る() throws Exception {
        MvcResult list = mvc.perform(get(LIST_URL)).andReturn();
        MvcResult start = mvc.perform(post(LIST_URL).with(csrf())).andReturn();

        assertThat(list.getResponse().getRedirectedUrl()).endsWith("/login");
        assertThat(start.getResponse().getRedirectedUrl()).endsWith("/login");
        verify(outageService, never()).start(any(), any());
    }

    @Test
    void CSRFのトークンのない送信は拒まれ記録しない() throws Exception {
        Cookie session = login(user(Set.of(Role.DATA_STEWARD)));

        MvcResult rejected = mvc.perform(post(LIST_URL)
                        .cookie(session)
                        .param("dataSourceId", sourceId.toString())
                        .param("startedAt", "2026-12-02 10:00"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        assertThat(rejected.getResponse().getRedirectedUrl()).doesNotStartWith(LIST_URL);
        verify(outageService, never()).start(any(), any());
    }

    private String user(Set<Role> roles) {
        boolean shipperRole = roles.contains(Role.SHIPPER);
        String email = "outage-test-" + UUID.randomUUID() + "@example.com";
        UserId userId = new UserId(UUID.randomUUID());
        if (roles.contains(Role.DATA_STEWARD)) {
            stewardId = userId.value();
        }
        users.add(User.of(
                userId,
                (shipperRole ? shipper : operator).id(),
                EmailAddress.of(email),
                "利用者",
                passwordEncoder.encode(PASSWORD),
                UserStatus.ACTIVE,
                roles));
        totpCredentials.add(TotpCredential.enroll(
                userId, cipher.encrypt(TOTP_SECRET.clone(), userId), new UtcInstant(clock.instant())));
        return email;
    }

    private Cookie login(String email) throws Exception {
        return new IdentityLogins(mvc, jdbc, totpCredentials, totpCodes, clock).login(email);
    }
}
