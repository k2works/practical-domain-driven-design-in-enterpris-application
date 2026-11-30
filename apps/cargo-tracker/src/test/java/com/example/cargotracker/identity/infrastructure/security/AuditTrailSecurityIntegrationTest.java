package com.example.cargotracker.identity.infrastructure.security;

import static com.example.cargotracker.identity.IdentityLogins.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.cargotracker.identity.IdentityLogins;
import com.example.cargotracker.identity.domain.model.aggregates.Company;
import com.example.cargotracker.identity.domain.model.aggregates.TotpCredential;
import com.example.cargotracker.identity.domain.model.aggregates.TotpCredentialRepository;
import com.example.cargotracker.identity.domain.model.aggregates.User;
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
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 監査証跡の照会（S-21）の認可と、権限のない照会の記録（US-17 AC2、IA-INV-08。Bolt 68。CP-68-1・CP-68-2）を、本物のフィルターの連なりと
 * PostgreSQL の上で確かめる。
 */
class AuditTrailSecurityIntegrationTest extends IdentitySpyIntegrationTestBase {

    private static final Instant LOGIN_AT = Instant.parse("2026-11-09T00:00:00Z");
    private static final byte[] TOTP_SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final String URL = "/staff/audit-records";
    private static final String QUERY = URL + "?from=2026-11-09&to=2026-11-09";

    @Autowired
    MockMvc mvc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Clock clock;

    @Autowired
    TotpCredentialRepository totpCredentials;

    @Autowired
    AesGcmSecretCipher cipher;

    private Company operator;
    private Company shipper;

    @BeforeEach
    void 時計を戻し企業を登録する() {
        ((MutableClock) clock).setInstant(LOGIN_AT);
        operator = Company.of(new CompanyId(UUID.randomUUID()), "A 社", CompanyKind.OPERATOR, true);
        companies.add(operator);
        shipper = Company.of(new CompanyId(UUID.randomUUID()), "荷主 A", CompanyKind.SHIPPER, true);
        companies.add(shipper);
    }

    @Test
    void 監査担当者はホームと同じ画面で照会でき照会は記録しない() throws Exception {
        String email = user(operator, Role.AUDITOR);
        Cookie session = logins().login(email);

        String page = mvc.perform(get(QUERY).cookie(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(page).contains(">監査証跡</a>").contains(">ログインの成功</td>");
        assertThat(deniedRowsOf(email)).isZero();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "AUDITOR", mode = EnumSource.Mode.EXCLUDE)
    void 監査担当者でない役割の照会は403で何も開示せず試行を1行記録する(Role role) throws Exception {
        String email = user(role == Role.SHIPPER ? shipper : operator, role);
        Cookie session = logins().login(email);

        String page = mvc.perform(get(QUERY).cookie(session))
                .andExpect(status().isForbidden())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(page).doesNotContain("ログインの成功").doesNotContain("<table");
        assertThat(jdbc.queryForMap(
                        "SELECT result, reason, target_type, target_id, before_state, after_state"
                                + " FROM identity.audit_record WHERE action = 'AUDIT_ACCESS_DENIED' AND actor_user_id = ?",
                        logins().userIdOf(email).value()))
                .containsEntry("result", "FAILURE")
                .containsEntry("reason", "NOT_AUDITOR")
                .containsEntry("target_type", "AUDIT_TRAIL")
                .containsEntry("target_id", "audit-records")
                .containsEntry("before_state", null)
                .containsEntry("after_state", null);
    }

    @Test
    void 下の階層のURLと書き込みの要求も試行として記録する() throws Exception {
        String email = user(operator, Role.SALES);
        Cookie session = logins().login(email);

        mvc.perform(get(URL + "/export").cookie(session)).andExpect(status().isForbidden());
        mvc.perform(post(URL).cookie(session).with(csrf())).andExpect(status().isForbidden());

        assertThat(deniedRowsOf(email)).isEqualTo(2);
    }

    @Test
    void ログインの前と認証コードの前の要求はログインへ移し記録しない() throws Exception {
        String email = user(operator, Role.SALES);
        int before = allDeniedRows();

        mvc.perform(get(QUERY)).andExpect(status().is3xxRedirection());
        mvc.perform(get(QUERY).cookie(logins().loginWithPassword(email)))
                .andExpect(redirectedUrl("/login/totp?factor.type=totp&factor.reason=missing"));

        assertThat(allDeniedRows()).isEqualTo(before);
    }

    @Test
    void ほかの画面の403は監査証跡の照会の試行にしない() throws Exception {
        String email = user(operator, Role.SALES);
        Cookie session = logins().login(email);

        mvc.perform(get("/staff/kpi-observations").cookie(session)).andExpect(status().isForbidden());

        assertThat(deniedRowsOf(email)).isZero();
    }

    private int deniedRowsOf(String email) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM identity.audit_record WHERE action = 'AUDIT_ACCESS_DENIED' AND actor_user_id = ?",
                Integer.class,
                logins().userIdOf(email).value());
    }

    private int allDeniedRows() {
        return jdbc.queryForObject(
                "SELECT count(*) FROM identity.audit_record WHERE action = 'AUDIT_ACCESS_DENIED'", Integer.class);
    }

    private String user(Company company, Role role) {
        String email = "audit-trail-test-" + UUID.randomUUID() + "@example.com";
        UserId userId = new UserId(UUID.randomUUID());
        users.add(User.of(
                userId,
                company.id(),
                EmailAddress.of(email),
                "利用者 " + role.name(),
                passwordEncoder.encode(PASSWORD),
                UserStatus.ACTIVE,
                Set.of(role)));
        totpCredentials.add(TotpCredential.enroll(
                userId, cipher.encrypt(TOTP_SECRET.clone(), userId), new UtcInstant(clock.instant())));
        return email;
    }

    private IdentityLogins logins() {
        return new IdentityLogins(mvc, jdbc, totpCredentials, totpCodes, clock);
    }
}
