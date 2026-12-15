package com.example.cargotracker.identity.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 外側とは別のトランザクションに監査記録を書く部品（Bolt 102。W6 レビュー M-4）。 */
class IndependentAuditAppenderTest {

    private final AuditRecord record = AuditRecord.adminScopeDenied(
            new UserId(UUID.randomUUID()),
            new CompanyId(UUID.randomUUID()),
            new UserId(UUID.randomUUID()),
            new UtcInstant(Instant.parse("2026-12-15T00:00:00Z")));

    @Test
    void 外側のトランザクションがなければ自分のトランザクションで追記する() {
        AuditRecordRepository auditRecords = mock(AuditRecordRepository.class);
        RecordingTransactions transactions = new RecordingTransactions();

        new IndependentAuditAppender(auditRecords, transactions).append(record);

        verify(auditRecords).append(record);
        org.assertj.core.api.Assertions.assertThat(transactions.executed).isEqualTo(1);
    }

    @Test
    void 追記が失敗したら例外が呼び出し元に伝わる() {
        AuditRecordRepository auditRecords = mock(AuditRecordRepository.class);
        doThrow(new IllegalStateException("監査の表に届かない")).when(auditRecords).append(any());
        IndependentAuditAppender appender = new IndependentAuditAppender(auditRecords, new RecordingTransactions());

        assertThatThrownBy(() -> appender.append(record)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 外側のトランザクションの中では呼べず何も書かない() {
        // 外側に合流すると、外側のロールバックで試行の記録も消える
        AuditRecordRepository auditRecords = mock(AuditRecordRepository.class);
        IndependentAuditAppender appender = new IndependentAuditAppender(auditRecords, new RecordingTransactions());
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThatThrownBy(() -> appender.append(record)).isInstanceOf(IllegalStateException.class);
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
        verifyNoInteractions(auditRecords);
    }

    /** トランザクションを開かずにそのまま呼び、呼ばれた回数を数える（単体テスト用）。 */
    private static final class RecordingTransactions extends TransactionTemplate {
        private int executed;

        @Override
        public <T> T execute(TransactionCallback<T> action) {
            executed++;
            return action.doInTransaction(new SimpleTransactionStatus());
        }
    }
}
