package com.example.cargotracker.identity.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** 範囲外の試行の記録のサービス（Bolt 34b）。追記が失敗したら例外にする（画面は 500 にし、404 で隠さない。IA-INV-08）。 */
class AdministrationScopeDenialServiceTest {

    @Test
    void 管理範囲の外の試行を対象の利用者とともに失敗として1件書く() {
        // Bolt 102 の手順 (1)。部品へ寄せる前の振る舞いを固定する
        java.util.List<com.example.cargotracker.identity.domain.model.aggregates.AuditRecord> written =
                new java.util.ArrayList<>();
        AuditRecordRepository auditRecords = mock(AuditRecordRepository.class);
        org.mockito.Mockito.doAnswer(call -> written.add(call.getArgument(0)))
                .when(auditRecords)
                .append(any());
        Instant now = Instant.parse("2026-10-16T09:00:00Z");
        AdministrationScopeDenialService service = new AdministrationScopeDenialService(
                new IndependentAuditAppender(auditRecords, new ImmediateTransactions()),
                Clock.fixed(now, ZoneOffset.UTC));
        AuthenticatedActor admin = new AuthenticatedActor(
                new UserId(UUID.randomUUID()),
                new CompanyId(UUID.randomUUID()),
                Set.of(Role.SYSTEM_ADMIN),
                "管理",
                "A 社");
        UserId target = new UserId(UUID.randomUUID());

        service.recordDenied(admin, target);

        org.assertj.core.api.Assertions.assertThat(written).singleElement().satisfies(denied -> {
            org.assertj.core.api.Assertions.assertThat(denied.action())
                    .isEqualTo(
                            com.example.cargotracker.identity.domain.model.valueobjects.AuditAction.ADMIN_SCOPE_DENIED);
            org.assertj.core.api.Assertions.assertThat(denied.actorUserId()).isEqualTo(admin.userId());
            org.assertj.core.api.Assertions.assertThat(denied.occurredAt().instant())
                    .isEqualTo(now);
        });
    }

    @Test
    void 監査を書けなければ例外になる() {
        AuditRecordRepository auditRecords = mock(AuditRecordRepository.class);
        doThrow(new IllegalStateException("監査の表に届かない")).when(auditRecords).append(any());
        AdministrationScopeDenialService service = new AdministrationScopeDenialService(
                new IndependentAuditAppender(auditRecords, new ImmediateTransactions()),
                Clock.fixed(Instant.parse("2026-10-16T09:00:00Z"), ZoneOffset.UTC));
        AuthenticatedActor admin = new AuthenticatedActor(
                new UserId(UUID.randomUUID()),
                new CompanyId(UUID.randomUUID()),
                Set.of(Role.SYSTEM_ADMIN),
                "管理",
                "A 社");
        UserId target = new UserId(UUID.randomUUID());

        assertThatThrownBy(() -> service.recordDenied(admin, target)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 外側のトランザクションの中では呼べない() {
        AdministrationScopeDenialService service = new AdministrationScopeDenialService(
                new IndependentAuditAppender(mock(AuditRecordRepository.class), new ImmediateTransactions()),
                Clock.systemUTC());
        AuthenticatedActor admin = new AuthenticatedActor(
                new UserId(UUID.randomUUID()),
                new CompanyId(UUID.randomUUID()),
                Set.of(Role.SYSTEM_ADMIN),
                "管理",
                "A 社");
        UserId target = new UserId(UUID.randomUUID());
        org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThatThrownBy(() -> service.recordDenied(admin, target)).isInstanceOf(IllegalStateException.class);
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    /** トランザクションを開かずにそのまま呼ぶ（単体テスト用）。 */
    private static final class ImmediateTransactions extends TransactionTemplate {
        @Override
        public <T> T execute(TransactionCallback<T> action) {
            return action.doInTransaction(new SimpleTransactionStatus());
        }
    }
}
