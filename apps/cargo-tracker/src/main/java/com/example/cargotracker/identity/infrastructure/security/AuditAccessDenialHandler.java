package com.example.cargotracker.identity.infrastructure.security;

import com.example.cargotracker.identity.application.internal.commandservices.AuditAccessDenialService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;

/**
 * 監査証跡の照会（S-21）の認可の拒否を監査記録に書いてから、今の拒否の処理に渡す（US-17 AC2、IA-INV-08。Bolt 68。CP-68-2）。記録するのは、
 * 2 つの要素でログインを済ませた利用者の {@code /staff/audit-records} とその下の URL の拒否だけで、CSRF のトークンの拒否は含めない。記録に
 * 失敗しても拒否の応答は変えず、エラーのログを残す。
 */
public class AuditAccessDenialHandler implements AccessDeniedHandler {

    private static final Logger LOG = LoggerFactory.getLogger(AuditAccessDenialHandler.class);
    private static final String AUDIT_PATH = "/staff/audit-records";

    private final AccessDeniedHandler delegate;
    private final AuditAccessDenialService denialService;

    public AuditAccessDenialHandler(AccessDeniedHandler delegate, AuditAccessDenialService denialService) {
        this.delegate = delegate;
        this.denialService = denialService;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
            throws IOException, ServletException {
        if (isAuditQuery(request) && !(exception instanceof CsrfException)) {
            recordAttempt(SecurityContextHolder.getContext().getAuthentication());
        }
        delegate.handle(request, response, exception);
    }

    private static boolean isAuditQuery(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals(AUDIT_PATH) || path.startsWith(AUDIT_PATH + "/");
    }

    private void recordAttempt(Authentication authentication) {
        if (authentication == null
                || !(authentication.getPrincipal() instanceof CargoUserDetails details)
                || !AuthenticationFactors.fullyAuthenticated(authentication)) {
            // 要素の足りない利用者は、今の処理が足りない要素の画面へ導く
            return;
        }
        try {
            denialService.recordDenied(details.actor().userId(), details.actor().companyId());
        } catch (RuntimeException e) {
            LOG.error(
                    "権限のない監査証跡の照会の試行を記録できなかった: 利用者 {}", details.actor().userId().value(), e);
        }
    }
}
