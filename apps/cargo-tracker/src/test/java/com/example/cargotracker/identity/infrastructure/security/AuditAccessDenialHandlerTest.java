package com.example.cargotracker.identity.infrastructure.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.cargotracker.identity.application.internal.commandservices.AuditAccessDenialService;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.MissingCsrfTokenException;

/** 権限のない監査証跡の照会の記録を足す、認可の拒否の処理（US-17 AC2。Bolt 68。CP-68-2）。 */
class AuditAccessDenialHandlerTest {

    private static final UserId USER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000068201"));
    private static final CompanyId COMPANY = new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000068202"));

    private final AccessDeniedHandler delegate = mock(AccessDeniedHandler.class);
    private final AuditAccessDenialService service = mock(AuditAccessDenialService.class);
    private final AuditAccessDenialHandler handler = new AuditAccessDenialHandler(delegate, service);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void loggedIn(String... factors) {
        CargoUserDetails details = new CargoUserDetails(
                new AuthenticatedActor(USER, COMPANY, Set.of(Role.SALES), "営業", "A 社", Set.of()),
                "sales@example.com",
                true,
                "{noop}x");
        List<GrantedAuthority> authorities = new java.util.ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_SALES"));
        for (String factor : factors) {
            authorities.add(FactorGrantedAuthority.fromAuthority(factor));
        }
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(details, null, authorities));
    }

    private void deny(String path, AccessDeniedException exception) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/app" + path);
        request.setContextPath("/app");
        MockHttpServletResponse response = new MockHttpServletResponse();
        handler.handle(request, response, exception);
        verify(delegate).handle(request, response, exception);
    }

    @ParameterizedTest
    @CsvSource({"/staff/audit-records", "/staff/audit-records/export"})
    void 監査証跡の照会の拒否は記録してから今の処理に渡す(String path) throws Exception {
        loggedIn("FACTOR_PASSWORD", "FACTOR_TOTP");

        deny(path, new AccessDeniedException("denied"));

        verify(service).recordDenied(USER, COMPANY);
    }

    @ParameterizedTest
    @CsvSource({"/staff/audit-records-other", "/staff/kpi-observations", "/staff/users"})
    void ほかの画面の拒否は記録しない(String path) throws Exception {
        loggedIn("FACTOR_PASSWORD", "FACTOR_TOTP");

        deny(path, new AccessDeniedException("denied"));

        verify(service, never()).recordDenied(any(), any());
    }

    @Test
    void 認証の要素が足りない拒否は記録しない() throws Exception {
        loggedIn("FACTOR_PASSWORD");

        deny("/staff/audit-records", new AccessDeniedException("denied"));

        verify(service, never()).recordDenied(any(), any());
    }

    @Test
    void CSRFのトークンの拒否は照会の試行にしない() throws Exception {
        loggedIn("FACTOR_PASSWORD", "FACTOR_TOTP");

        deny("/staff/audit-records", new MissingCsrfTokenException(null));

        verify(service, never()).recordDenied(any(), any());
    }

    @Test
    void 記録に失敗しても拒否は今の処理に渡す() throws Exception {
        loggedIn("FACTOR_PASSWORD", "FACTOR_TOTP");
        willThrow(new DataAccessResourceFailureException("db")).given(service).recordDenied(any(), any());

        deny("/staff/audit-records", new AccessDeniedException("denied"));
    }
}
