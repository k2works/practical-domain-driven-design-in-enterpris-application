package com.example.cargotracker.identity.application.internal.commandservices;

import com.example.cargotracker.identity.application.internal.outboundservices.acl.BookingPartyLookup;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyUserDirectory;
import com.example.cargotracker.identity.domain.model.aggregates.DuplicateAccessGrantException;
import com.example.cargotracker.identity.domain.model.valueobjects.InvitableBooking;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * 予約の荷受人を招待する入力ポート（US-19 AC1・AC3・AC5・AC6。IA-INV-05。W14 の Bolt 90）。招待できるのは、予約の荷主企業の荷主担当者だけ。
 * 指定先が予約の荷受人と一致しなければ発行せず（予約の情報は開示しない）、荷受人企業に利用者がいなければ発行せず、同じ予約・荷受人に開いた
 * 許可があれば重ねて発行せず既存の状態を返す。発行は、参照許可の追加と監査記録 {@code ACCESS_GRANT_INVITED} を 1 つのトランザクションで書く。
 * 並行した招待は部分一意索引が弾き（{@link DuplicateAccessGrantException}）、そのときも既存の状態を返す。発行の確定の後に、荷受人企業の利用者全員へ招待メールを送る（{@link ConsigneeInvitationNotifier}。W14 の Bolt 91）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code IdentityConfiguration} が担う。
 */
@Service
public class ConsigneeInvitationService {

    private final BookingPartyLookup bookings;
    private final AccessGrantRepository grants;
    private final CompanyUserDirectory directory;
    private final AuditRecordRepository auditRecords;
    private static final int MAX_ATTEMPTS = 3;

    private final ConsigneeInvitationNotifier notifier;
    private final Clock clock;
    private final TransactionOperations transactions;

    public ConsigneeInvitationService(
            BookingPartyLookup bookings,
            AccessGrantRepository grants,
            CompanyUserDirectory directory,
            AuditRecordRepository auditRecords,
            ConsigneeInvitationNotifier notifier,
            Clock clock,
            TransactionOperations transactions) {
        this.bookings = bookings;
        this.grants = grants;
        this.directory = directory;
        this.auditRecords = auditRecords;
        this.notifier = notifier;
        this.clock = clock;
        this.transactions = transactions;
    }

    /**
     * 予約の荷受人を招待する。
     *
     * @param actor 操作者
     * @param trackingNumber 追跡番号
     * @param consigneeCompanyId 指定された荷受人企業
     */
    public ConsigneeInvitationOutcome invite(AuthenticatedActor actor, String trackingNumber, UUID consigneeCompanyId) {
        if (!actor.hasRole(Role.SHIPPER)) {
            return new ConsigneeInvitationOutcome.Forbidden();
        }
        Optional<InvitableBooking> found = bookings.find(trackingNumber);
        if (found.isEmpty()) {
            return new ConsigneeInvitationOutcome.NotFound();
        }
        InvitableBooking booking = found.get();
        if (!booking.shipperCompanyId().equals(actor.companyId())) {
            return new ConsigneeInvitationOutcome.OutOfScope();
        }
        CompanyId consignee = booking.consigneeCompanyId();
        if (consigneeCompanyId == null || !consignee.value().equals(consigneeCompanyId)) {
            return new ConsigneeInvitationOutcome.NotConsignee();
        }
        if (!directory.hasActiveUser(consignee)) {
            return new ConsigneeInvitationOutcome.NoRegisteredUser();
        }
        return issueWithRetry(actor, booking, consignee);
    }

    /**
     * 発行を試みる。同時の操作に負けたとき（期限切れの招待を閉じる更新が版で負ける、一意制約に当たる）は、最新を読み直してやり直す。
     * 読み直して有効な招待があればそれを返し、開いた許可がなければ（受諾側が先に期限切れにした）もう一度発行する。
     */
    private ConsigneeInvitationOutcome issueWithRetry(
            AuthenticatedActor actor, InvitableBooking booking, CompanyId consignee) {
        for (int attempt = 1; ; attempt++) {
            UtcInstant now = new UtcInstant(clock.instant());
            Optional<AccessGrant> open = grants.findOpen(booking.bookingId(), consignee);
            if (open.isPresent() && open.get().blocksNewInvitation(now)) {
                return new ConsigneeInvitationOutcome.AlreadyInvited(open.get());
            }
            try {
                AccessGrant issued = transactions.execute(status -> issue(actor, booking, open, now));
                // メールは発行の確定の後に送る（トランザクションの外。送れなくても発行は残る）
                return new ConsigneeInvitationOutcome.Invited(issued, notifier.notify(issued));
            } catch (DuplicateAccessGrantException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    // 競合が続いている。想定していない状態なので、握りつぶさず例外にする
                    throw e;
                }
            }
        }
    }

    /** 期限を過ぎた古い招待を閉じ、新しい招待と監査記録を書く。 */
    private AccessGrant issue(
            AuthenticatedActor actor, InvitableBooking booking, Optional<AccessGrant> expired, UtcInstant now) {
        expired.ifPresent(old -> {
            long readVersion = old.version();
            old.expire();
            if (!grants.update(old, readVersion)) {
                throw new DuplicateAccessGrantException("期限を過ぎた招待を閉じる間に更新された", null);
            }
        });
        AccessGrant grant = AccessGrant.invite(booking.bookingId(), booking.consigneeCompanyId(), actor.userId(), now);
        grants.add(grant);
        auditRecords.append(AuditRecord.accessGrantInvited(actor.userId(), actor.companyId(), grant.id(), now));
        return grant;
    }
}
