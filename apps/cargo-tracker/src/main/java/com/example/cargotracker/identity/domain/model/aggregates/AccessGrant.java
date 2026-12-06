package com.example.cargotracker.identity.domain.model.aggregates;

import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.shared.annotation.ddd.AggregateRoot;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 参照許可。荷主担当者が予約単位で荷受人に与える照会の許可（BR-07、IA-INV-05。US-19。W14 の Bolt 90）。Bolt 90 は招待までを持つ。
 * 招待は、荷受人企業と予約を指し、招待の日から {@link #VALIDITY} の間だけ有効（W14 計画 CP-90-3、2026-12-05、human:kakimomokuri）。
 * 期限は、招待の時刻から求める 1 か所（{@link #invite}）に置く。
 */
@AggregateRoot
public final class AccessGrant {

    /** 招待の有効期間（招待の日から 14 日）。 */
    public static final Duration VALIDITY = Duration.ofDays(14);

    private final UUID id;
    private final UUID bookingId;
    private final CompanyId consigneeCompanyId;
    private final UserId consigneeUserId;
    private AccessGrantStatus status;
    private final UtcInstant validUntil;
    private final UserId invitedBy;
    private final UtcInstant invitedAt;
    private long version;

    private AccessGrant(
            UUID id,
            UUID bookingId,
            CompanyId consigneeCompanyId,
            UserId consigneeUserId,
            AccessGrantStatus status,
            UtcInstant validUntil,
            UserId invitedBy,
            UtcInstant invitedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.consigneeCompanyId = Objects.requireNonNull(consigneeCompanyId, "consigneeCompanyId");
        this.consigneeUserId = consigneeUserId;
        this.status = Objects.requireNonNull(status, "status");
        this.validUntil = Objects.requireNonNull(validUntil, "validUntil");
        this.invitedBy = Objects.requireNonNull(invitedBy, "invitedBy");
        this.invitedAt = Objects.requireNonNull(invitedAt, "invitedAt");
        this.version = version;
    }

    /**
     * 荷受人企業を予約に招待する。期限は招待の時刻から {@link #VALIDITY} 後。
     *
     * @param bookingId 予約 ID
     * @param consigneeCompanyId 予約の荷受人企業
     * @param invitedBy 招待した荷主担当者
     * @param at 招待の時刻
     */
    public static AccessGrant invite(UUID bookingId, CompanyId consigneeCompanyId, UserId invitedBy, UtcInstant at) {
        Objects.requireNonNull(at, "at");
        return new AccessGrant(
                UUID.randomUUID(),
                bookingId,
                consigneeCompanyId,
                null,
                AccessGrantStatus.INVITED,
                new UtcInstant(at.instant().plus(VALIDITY)),
                invitedBy,
                at,
                0);
    }

    /** 保存されている状態から組み立てる（リポジトリが使う）。 */
    public static AccessGrant reconstitute(
            UUID id,
            UUID bookingId,
            CompanyId consigneeCompanyId,
            UserId consigneeUserId,
            AccessGrantStatus status,
            UtcInstant validUntil,
            UserId invitedBy,
            UtcInstant invitedAt,
            long version) {
        return new AccessGrant(
                id, bookingId, consigneeCompanyId, consigneeUserId, status, validUntil, invitedBy, invitedAt, version);
    }

    /** 受諾されないまま有効期間を過ぎた招待か。受諾済み（{@code ACTIVE}）は有効期間で消えない。 */
    public boolean isExpiredInvitation(UtcInstant now) {
        return status == AccessGrantStatus.INVITED && !now.instant().isBefore(validUntil.instant());
    }

    /** 同じ予約・荷受人への新しい招待を妨げるか。期限を過ぎた招待は妨げない（{@link #expire()} で閉じてから招待し直す）。 */
    public boolean blocksNewInvitation(UtcInstant now) {
        return status.isOpen() && !isExpiredInvitation(now);
    }

    /** 期限を過ぎた招待を {@code EXPIRED} にする。 */
    public void expire() {
        if (status != AccessGrantStatus.INVITED) {
            throw new IllegalStateException("招待の状態でないので期限切れにできない: " + status);
        }
        status = AccessGrantStatus.EXPIRED;
        version++;
    }

    public UUID id() {
        return id;
    }

    public UUID bookingId() {
        return bookingId;
    }

    public CompanyId consigneeCompanyId() {
        return consigneeCompanyId;
    }

    /** 受諾した荷受人の利用者。受諾までは空。 */
    public Optional<UserId> consigneeUserId() {
        return Optional.ofNullable(consigneeUserId);
    }

    public AccessGrantStatus status() {
        return status;
    }

    public UtcInstant validUntil() {
        return validUntil;
    }

    public UserId invitedBy() {
        return invitedBy;
    }

    public UtcInstant invitedAt() {
        return invitedAt;
    }

    /** 楽観ロックの版。 */
    public long version() {
        return version;
    }
}
