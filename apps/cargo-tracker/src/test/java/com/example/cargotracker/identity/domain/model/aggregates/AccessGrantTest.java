package com.example.cargotracker.identity.domain.model.aggregates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 参照許可（US-19。W14 の Bolt 90）。招待の期限は招待の日から 14 日で、期限の境界の同時刻は期限切れ。 */
class AccessGrantTest {

    private static final Instant INVITED_AT = Instant.parse("2026-12-07T01:00:00Z");
    private static final UtcInstant NOW = new UtcInstant(INVITED_AT);

    private static AccessGrant invited() {
        return AccessGrant.invite(
                UUID.randomUUID(), new CompanyId(UUID.randomUUID()), new UserId(UUID.randomUUID()), NOW);
    }

    @Test
    void 招待は招待中で始まり期限は招待の日から14日後で受諾した利用者はいない() {
        AccessGrant grant = invited();

        assertThat(grant.status()).isEqualTo(AccessGrantStatus.INVITED);
        assertThat(grant.validUntil().instant()).isEqualTo(Instant.parse("2026-12-21T01:00:00Z"));
        assertThat(grant.invitedAt()).isEqualTo(NOW);
        assertThat(grant.consigneeUserId()).isEmpty();
        assertThat(grant.version()).isZero();
    }

    @Test
    void 期限の1秒前は有効で期限の同時刻から期限切れになる() {
        AccessGrant grant = invited();
        Instant until = grant.validUntil().instant();

        assertThat(grant.isExpiredInvitation(new UtcInstant(until.minusSeconds(1))))
                .isFalse();
        assertThat(grant.isExpiredInvitation(new UtcInstant(until))).isTrue();
        assertThat(grant.isExpiredInvitation(new UtcInstant(until.plusSeconds(1))))
                .isTrue();
    }

    @Test
    void 期限内の招待は新しい招待を妨げ期限を過ぎた招待は妨げない() {
        AccessGrant grant = invited();
        Instant until = grant.validUntil().instant();

        assertThat(grant.blocksNewInvitation(new UtcInstant(until.minusSeconds(1))))
                .isTrue();
        assertThat(grant.blocksNewInvitation(new UtcInstant(until))).isFalse();
    }

    @Test
    void 受諾済みの許可は有効期間を過ぎても新しい招待を妨げる() {
        AccessGrant active = AccessGrant.reconstitute(
                UUID.randomUUID(),
                UUID.randomUUID(),
                new CompanyId(UUID.randomUUID()),
                new UserId(UUID.randomUUID()),
                AccessGrantStatus.ACTIVE,
                new UtcInstant(INVITED_AT.plusSeconds(10)),
                new UserId(UUID.randomUUID()),
                NOW,
                NOW,
                null,
                null,
                1);

        assertThat(active.isExpiredInvitation(new UtcInstant(INVITED_AT.plusSeconds(3600))))
                .isFalse();
        assertThat(active.blocksNewInvitation(new UtcInstant(INVITED_AT.plusSeconds(3600))))
                .isTrue();
    }

    @Test
    void 招待中の許可を取り消すと取り消した荷主担当者と時刻が残り取消し済みになり版が進む() {
        AccessGrant grant = invited();
        UserId by = new UserId(UUID.randomUUID());
        UtcInstant at = new UtcInstant(INVITED_AT.plusSeconds(60));

        grant.revoke(by, at);

        assertThat(grant.status()).isEqualTo(AccessGrantStatus.REVOKED);
        assertThat(grant.revokedBy()).contains(by);
        assertThat(grant.revokedAt()).contains(at);
        assertThat(grant.version()).isEqualTo(1);
    }

    @Test
    void 受諾済みの許可も取り消せて受諾した利用者は残る() {
        AccessGrant grant = invited();
        UserId consignee = new UserId(UUID.randomUUID());
        grant.accept(consignee, new UtcInstant(INVITED_AT.plusSeconds(10)));

        grant.revoke(new UserId(UUID.randomUUID()), new UtcInstant(INVITED_AT.plusSeconds(20)));

        assertThat(grant.status()).isEqualTo(AccessGrantStatus.REVOKED);
        assertThat(grant.consigneeUserId()).contains(consignee);
        assertThat(grant.version()).isEqualTo(2);
    }

    @Test
    void 取り消し済みと期限切れの許可は取り消せない() {
        AccessGrant revoked = invited();
        UserId by = new UserId(UUID.randomUUID());
        revoked.revoke(by, NOW);
        AccessGrant expired = invited();
        expired.expire();

        assertThatThrownBy(() -> revoked.revoke(by, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> expired.revoke(by, NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 期限切れにすると状態が期限切れになり版が進む() {
        AccessGrant grant = invited();

        grant.expire();

        assertThat(grant.status()).isEqualTo(AccessGrantStatus.EXPIRED);
        assertThat(grant.version()).isEqualTo(1);
        assertThat(grant.blocksNewInvitation(NOW)).isFalse();
    }

    @Test
    void 受諾すると有効になり受諾した利用者と時刻が残り版が進む() {
        AccessGrant grant = invited();
        UserId consignee = new UserId(UUID.randomUUID());
        UtcInstant at = new UtcInstant(INVITED_AT.plusSeconds(60));

        grant.accept(consignee, at);

        assertThat(grant.status()).isEqualTo(AccessGrantStatus.ACTIVE);
        assertThat(grant.consigneeUserId()).contains(consignee);
        assertThat(grant.acceptedAt()).contains(at);
        assertThat(grant.version()).isEqualTo(1);
    }

    @Test
    void 期限の同時刻の受諾は拒まれ期限の1秒前は受諾できる() {
        AccessGrant late = invited();
        AccessGrant inTime = invited();
        Instant until = late.validUntil().instant();

        UserId lateUser = new UserId(UUID.randomUUID());
        UtcInstant atLimit = new UtcInstant(until);
        assertThatThrownBy(() -> late.accept(lateUser, atLimit)).isInstanceOf(IllegalStateException.class);
        inTime.accept(new UserId(UUID.randomUUID()), new UtcInstant(until.minusSeconds(1)));
        assertThat(inTime.status()).isEqualTo(AccessGrantStatus.ACTIVE);
    }

    @Test
    void 招待中でない許可は受諾できない() {
        AccessGrant grant = invited();
        grant.expire();

        UserId user = new UserId(UUID.randomUUID());
        assertThatThrownBy(() -> grant.accept(user, NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 招待中でない許可は期限切れにできない() {
        AccessGrant grant = invited();
        grant.expire();

        assertThatThrownBy(grant::expire).isInstanceOf(IllegalStateException.class);
    }
}
