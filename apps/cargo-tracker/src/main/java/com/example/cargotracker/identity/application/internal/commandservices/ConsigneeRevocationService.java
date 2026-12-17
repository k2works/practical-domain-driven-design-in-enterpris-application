package com.example.cargotracker.identity.application.internal.commandservices;

import com.example.cargotracker.identity.application.internal.outboundservices.acl.BookingPartyLookup;
import com.example.cargotracker.identity.domain.events.AccessGrantRevoked;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.InvitableBooking;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * 参照許可を取り消す入力ポート（US-19 AC4。IA-INV-06。W14 の Bolt 92）。取り消せるのは、予約の荷主企業の荷主担当者だけ。
 * 他社の予約と、自社の予約のものではない許可の ID は中身を明かさず（試行の記録のため区別して渡す）、すでに閉じた許可（取消し済み・期限切れ・
 * 有効期間を過ぎた招待）は重ねて取り消さない。取消しは、許可の更新・監査記録 {@code ACCESS_GRANT_REVOKED}・DE-15 の発行を 1 つの
 * トランザクションで行う。荷受人の画面は許可の状態を request ごとに DB から引くので、確定した直後の request から参照できない。
 * 受諾と同時のときは版の検査で負けた側が最新を読み直し、取消しは最新の状態に重ねて行う（受諾が先でも取消しは失われない）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code IdentityConfiguration} が行う。
 */
@Service
public class ConsigneeRevocationService {

    /** 版の競合で読み直す回数の上限（受諾と取消しの同時は 1 回で収まる。無限に回さない）。 */
    private static final int MAX_ATTEMPTS = 3;

    private final BookingPartyLookup bookings;
    private final AccessGrantRepository grants;
    private final AuditRecordRepository auditRecords;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final TransactionOperations transactions;

    public ConsigneeRevocationService(
            BookingPartyLookup bookings,
            AccessGrantRepository grants,
            AuditRecordRepository auditRecords,
            ApplicationEventPublisher events,
            Clock clock,
            TransactionOperations transactions) {
        this.bookings = bookings;
        this.grants = grants;
        this.auditRecords = auditRecords;
        this.events = events;
        this.clock = clock;
        this.transactions = transactions;
    }

    /**
     * 参照許可を取り消す。
     *
     * @param actor 操作者
     * @param trackingNumber 追跡番号
     * @param grantId 参照許可の ID
     */
    public ConsigneeRevocationOutcome revoke(AuthenticatedActor actor, String trackingNumber, UUID grantId) {
        if (!actor.hasRole(Role.SHIPPER)) {
            return new ConsigneeRevocationOutcome.Forbidden();
        }
        Optional<InvitableBooking> found = bookings.find(trackingNumber);
        if (found.isEmpty()) {
            return new ConsigneeRevocationOutcome.NotFound();
        }
        InvitableBooking booking = found.get();
        if (!booking.shipperCompanyId().equals(actor.companyId())) {
            return new ConsigneeRevocationOutcome.OutOfScopeBooking();
        }
        Optional<AccessGrant> grant = grants.findById(grantId);
        if (grant.isEmpty()) {
            return new ConsigneeRevocationOutcome.NotFound();
        }
        if (!grant.get().bookingId().equals(booking.bookingId())) {
            return new ConsigneeRevocationOutcome.OutOfScopeGrant();
        }
        return revokeLatest(actor, grant.get());
    }

    private ConsigneeRevocationOutcome revokeLatest(AuthenticatedActor actor, AccessGrant first) {
        AccessGrant grant = first;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            UtcInstant now = new UtcInstant(clock.instant());
            boolean expired = grant.isExpiredInvitation(now);
            if (!grant.status().isOpen() || expired) {
                return new ConsigneeRevocationOutcome.AlreadyClosed(
                        expired ? AccessGrantStatus.EXPIRED : grant.status());
            }
            AccessGrantStatus before = grant.status();
            long readVersion = grant.version();
            AccessGrant target = grant;
            Boolean done = transactions.execute(status -> revoke(actor, target, before, readVersion, now));
            if (Boolean.TRUE.equals(done)) {
                return new ConsigneeRevocationOutcome.Revoked(grant, before);
            }
            // 同時に受諾された（または取り消された）。最新を読み直して、その状態に重ねて取り消す
            grant = grants.findById(grant.id()).orElseThrow();
        }
        throw new IllegalStateException("参照許可の取消しが版の競合で完了しなかった: " + first.id());
    }

    private boolean revoke(
            AuthenticatedActor actor, AccessGrant grant, AccessGrantStatus before, long readVersion, UtcInstant now) {
        grant.revoke(actor.userId(), now);
        if (!grants.update(grant, readVersion)) {
            return false;
        }
        auditRecords.append(AuditRecord.accessGrantRevoked(
                actor.userId(), actor.companyId(), grant.id(), before.name(), grant.version(), now));
        events.publishEvent(new AccessGrantRevoked(
                grant.id(), grant.bookingId(), grant.consigneeCompanyId().value(), now));
        return true;
    }
}
