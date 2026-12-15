package com.example.cargotracker.identity.application.internal.commandservices;

import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 外側の業務のトランザクションとは別に、監査記録を 1 件追記する部品（Bolt 102。W6 横断レビュー M-4）。範囲外の試行や権限のない照会の試行のように、
 * 業務の操作が拒まれても（ロールバックされても）残すべき記録に使う。外側のトランザクションの中では呼べない（合流すると、外側のロールバックで
 * 試行の記録も消える）。追記が失敗したら例外にする（画面は 500。404 で隠さない。IA-INV-08）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code IdentityConfiguration} が担う。
 */
@Service
public class IndependentAuditAppender {

    private final AuditRecordRepository auditRecords;
    private final TransactionTemplate transactionTemplate;

    public IndependentAuditAppender(AuditRecordRepository auditRecords, TransactionTemplate transactionTemplate) {
        this.auditRecords = auditRecords;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 自分のトランザクションで追記する。
     *
     * @param record 書く監査記録
     * @throws IllegalStateException 外側のトランザクションの中で呼んだとき
     */
    public void append(AuditRecord record) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("別のトランザクションに書く監査記録は、外側のトランザクションの中では呼べない（外側のロールバックで記録も消える）");
        }
        transactionTemplate.executeWithoutResult(status -> auditRecords.append(record));
    }
}
