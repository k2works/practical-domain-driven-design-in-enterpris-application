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
 * 参照許可。荷主担当者が予約単位で荷受人に与える照会の許可（BR-07、IA-INV-05。US-19。W14 の Bolt 90）。Bolt 90 は招待を、Bolt 91 は受諾を持つ。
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
    private UserId consigneeUserId;
    private AccessGrantStatus status;
    private final UtcInstant validUntil;
    private final UserId invitedBy;
    private final UtcInstant invitedAt;
    private UtcInstant acceptedAt;
    private UserId revokedBy;
    private UtcInstant revokedAt;
    private long version;

    @SuppressWarnings("java:S107") // 保存されている全項目を受ける組み立て。値の組を足すと写しが増えるだけ
    private AccessGrant(
            UUID id,
            UUID bookingId,
            CompanyId consigneeCompanyId,
            UserId consigneeUserId,
            AccessGrantStatus status,
            UtcInstant validUntil,
            UserId invitedBy,
            UtcInstant invitedAt,
            UtcInstant acceptedAt,
            UserId revokedBy,
            UtcInstant revokedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.consigneeCompanyId = Objects.requireNonNull(consigneeCompanyId, "consigneeCompanyId");
        this.consigneeUserId = consigneeUserId;
        this.status = Objects.requireNonNull(status, "status");
        this.validUntil = Objects.requireNonNull(validUntil, "validUntil");
        this.invitedBy = Objects.requireNonNull(invitedBy, "invitedBy");
        this.invitedAt = Objects.requireNonNull(invitedAt, "invitedAt");
        this.acceptedAt = acceptedAt;
        this.revokedBy = revokedBy;
        this.revokedAt = revokedAt;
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
                null,
                null,
                null,
                0);
    }

    /** 保存されている状態から組み立てる（リポジトリが使う）。 */
    @SuppressWarnings("java:S107") // 保存されている全項目を受ける組み立て（リポジトリだけが使う）
    public static AccessGrant reconstitute(
            UUID id,
            UUID bookingId,
            CompanyId consigneeCompanyId,
            UserId consigneeUserId,
            AccessGrantStatus status,
            UtcInstant validUntil,
            UserId invitedBy,
            UtcInstant invitedAt,
            UtcInstant acceptedAt,
            UserId revokedBy,
            UtcInstant revokedAt,
            long version) {
        return new AccessGrant(
                id,
                bookingId,
                consigneeCompanyId,
                consigneeUserId,
                status,
                validUntil,
                invitedBy,
                invitedAt,
                acceptedAt,
                revokedBy,
                revokedAt,
                version);
    }

    /** 受諾されないまま有効期間を過ぎた招待か。受諾済み（{@code ACTIVE}）は有効期間で消えない。 */
    public boolean isExpiredInvitation(UtcInstant now) {
        return status == AccessGrantStatus.INVITED && !now.instant().isBefore(validUntil.instant());
    }

    /** 同じ予約・荷受人への新しい招待を妨げるか。期限を過ぎた招待は妨げない（{@link #expire()} で閉じてから招待し直す）。 */
    public boolean blocksNewInvitation(UtcInstant now) {
        return status.isOpen() && !isExpiredInvitation(now);
    }

    /**
     * 招待を受諾する（US-19 AC2。W14 の Bolt 91）。招待中で、期限の前（同時刻は期限切れ）のときだけ受諾でき、受諾した利用者と時刻を残して
     * {@code ACTIVE} にする。受諾できるかは呼び手が確かめ、満たさなければ状態の違反。
     *
     * @param consignee 受諾した荷受人の利用者
     * @param at 受諾の時刻
     */
    public void accept(UserId consignee, UtcInstant at) {
        Objects.requireNonNull(consignee, "consignee");
        Objects.requireNonNull(at, "at");
        if (status != AccessGrantStatus.INVITED || isExpiredInvitation(at)) {
            throw new IllegalStateException("受諾できない招待: " + status);
        }
        consigneeUserId = consignee;
        acceptedAt = at;
        status = AccessGrantStatus.ACTIVE;
        version++;
    }

    /**
     * 参照許可を取り消す（US-19 AC4。IA-INV-06。W14 の Bolt 92）。招待中・受諾済みの許可だけを取り消せ、取り消した荷主担当者と時刻を残して
     * {@code REVOKED} にする。取り消せるか（有効期間を過ぎた招待でないか）は呼び手が確かめ、すでに閉じた許可は状態の違反。
     *
     * @param by 取り消した荷主担当者
     * @param at 取消しの時刻
     */
    public void revoke(UserId by, UtcInstant at) {
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(at, "at");
        if (!status.isOpen()) {
            throw new IllegalStateException("取り消せない参照許可: " + status);
        }
        revokedBy = by;
        revokedAt = at;
        status = AccessGrantStatus.REVOKED;
        version++;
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

    /** 受諾した時刻。受諾までは空。 */
    public Optional<UtcInstant> acceptedAt() {
        return Optional.ofNullable(acceptedAt);
    }

    /** 取り消した荷主担当者。取消しまでは空。 */
    public Optional<UserId> revokedBy() {
        return Optional.ofNullable(revokedBy);
    }

    /** 取り消した時刻。取消しまでは空。 */
    public Optional<UtcInstant> revokedAt() {
        return Optional.ofNullable(revokedAt);
    }

    /** 楽観ロックの版。 */
    public long version() {
        return version;
    }
}
