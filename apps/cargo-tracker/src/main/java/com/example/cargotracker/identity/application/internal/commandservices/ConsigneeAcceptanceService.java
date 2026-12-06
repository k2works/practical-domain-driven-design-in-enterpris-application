package com.example.cargotracker.identity.application.internal.commandservices;

import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * 招待を受諾する入力ポート（US-19 AC2。W14 の Bolt 91）。受諾できるのは、許可の荷受人企業の荷受人だけ。別の企業の許可は中身を返さず
 * （試行の記録のため区別して渡す）、すでに受諾済みなら重ねて受諾せず、有効期間を過ぎた招待は期限切れにして受諾しない。受諾は、許可の更新と
 * 監査記録 {@code ACCESS_GRANT_ACCEPTED} を 1 つのトランザクションで書く。同時の受諾は版で 1 つに絞る。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code IdentityConfiguration} が担う。
 */
@Service
public class ConsigneeAcceptanceService {

    private final AccessGrantRepository grants;
    private final AuditRecordRepository auditRecords;
    private final Clock clock;
    private final TransactionOperations transactions;

    public ConsigneeAcceptanceService(
            AccessGrantRepository grants,
            AuditRecordRepository auditRecords,
            Clock clock,
            TransactionOperations transactions) {
        this.grants = grants;
        this.auditRecords = auditRecords;
        this.clock = clock;
        this.transactions = transactions;
    }

    /**
     * 招待を受諾する。
     *
     * @param actor 操作者
     * @param grantId 参照許可の ID
     */
    public ConsigneeAcceptanceOutcome accept(AuthenticatedActor actor, UUID grantId) {
        if (!actor.hasRole(Role.CONSIGNEE)) {
            return new ConsigneeAcceptanceOutcome.Forbidden();
        }
        Optional<AccessGrant> found = grants.findById(grantId);
        if (found.isEmpty()) {
            return new ConsigneeAcceptanceOutcome.NotFound();
        }
        AccessGrant grant = found.get();
        if (!grant.consigneeCompanyId().equals(actor.companyId())) {
            return new ConsigneeAcceptanceOutcome.OutOfScope();
        }
        UtcInstant now = new UtcInstant(clock.instant());
        return switch (grant.status()) {
            case ACTIVE -> new ConsigneeAcceptanceOutcome.AlreadyAccepted(grant);
            case REVOKED, EXPIRED -> new ConsigneeAcceptanceOutcome.Closed(grant.status());
            case INVITED ->
                grant.isExpiredInvitation(now)
                        ? expire(grant)
                        : transactions.execute(status -> accept(actor, grant, now));
        };
    }

    private ConsigneeAcceptanceOutcome expire(AccessGrant grant) {
        long readVersion = grant.version();
        grant.expire();
        // 同時に別の操作が閉じて版で負けても、期限を過ぎた招待は受諾できないという結論は同じ（結果は見ない）
        grants.update(grant, readVersion);
        return new ConsigneeAcceptanceOutcome.Expired();
    }

    private ConsigneeAcceptanceOutcome accept(AuthenticatedActor actor, AccessGrant grant, UtcInstant now) {
        long readVersion = grant.version();
        grant.accept(actor.userId(), now);
        if (!grants.update(grant, readVersion)) {
            // 同時に受諾された（または取り消された）。最新を読み直して、その状態で返す
            AccessGrant latest = grants.findById(grant.id()).orElseThrow();
            return latest.status() == AccessGrantStatus.ACTIVE
                    ? new ConsigneeAcceptanceOutcome.AlreadyAccepted(latest)
                    : new ConsigneeAcceptanceOutcome.Closed(latest.status());
        }
        auditRecords.append(AuditRecord.accessGrantAccepted(actor.userId(), actor.companyId(), grant.id(), now));
        return new ConsigneeAcceptanceOutcome.Accepted(grant);
    }
}
