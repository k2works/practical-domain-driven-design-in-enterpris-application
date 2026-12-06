package com.example.cargotracker.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.Company;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyRepository;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyUserDirectory;
import com.example.cargotracker.identity.domain.model.aggregates.DuplicateAccessGrantException;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.CompanyKind;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 参照許可の保存と重複の防止、企業の利用者の有無（PostgreSQL。US-19。W14 の Bolt 90）。 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class MyBatisAccessGrantRepositoryIntegrationTest {

    private static final UtcInstant AT = new UtcInstant(Instant.parse("2026-12-07T01:00:00Z"));

    @Autowired
    AccessGrantRepository grants;

    @Autowired
    CompanyUserDirectory directory;

    @Autowired
    CompanyRepository companies;

    @Autowired
    JdbcTemplate jdbc;

    private Company consignee;
    private Company shipper;
    private UUID bookingId;

    @BeforeEach
    void companies() {
        consignee = Company.of(new CompanyId(UUID.randomUUID()), "荷受人株式会社", CompanyKind.CONSIGNEE, true);
        shipper = Company.of(new CompanyId(UUID.randomUUID()), "荷主株式会社", CompanyKind.SHIPPER, true);
        companies.add(consignee);
        companies.add(shipper);
        bookingId = UUID.randomUUID();
    }

    private AccessGrant invite() {
        return AccessGrant.invite(bookingId, consignee.id(), new UserId(UUID.randomUUID()), AT);
    }

    private UserId insertUser(Company company, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO identity.app_user"
                        + " (id, company_id, email, display_name, password_hash, status, version, created_at, updated_at)"
                        + " VALUES (?, ?, ?, '利用者', '{noop}x', ?, 0, now(), now())",
                id,
                company.id().value(),
                UUID.randomUUID() + "@example.com",
                status);
        return new UserId(id);
    }

    @Test
    void 招待を保存して開いた許可として読み直すと同じ() {
        AccessGrant saved = invite();
        grants.add(saved);

        assertThat(grants.findOpen(bookingId, consignee.id())).hasValueSatisfying(found -> {
            assertThat(found.id()).isEqualTo(saved.id());
            assertThat(found.status()).isEqualTo(AccessGrantStatus.INVITED);
            assertThat(found.validUntil()).isEqualTo(saved.validUntil());
            assertThat(found.invitedBy()).isEqualTo(saved.invitedBy());
            assertThat(found.invitedAt()).isEqualTo(AT);
            assertThat(found.consigneeUserId()).isEmpty();
            assertThat(found.version()).isZero();
        });
    }

    @Test
    void 同じ予約と荷受人企業に開いた許可は重ねて保存できない() {
        grants.add(invite());
        AccessGrant duplicate = invite();

        assertThatThrownBy(() -> grants.add(duplicate)).isInstanceOf(DuplicateAccessGrantException.class);
    }

    @Test
    void 取り消した許可と期限切れの許可は開いていないので新しく招待できる() {
        AccessGrant first = invite();
        grants.add(first);
        jdbc.update("UPDATE identity.access_grant SET status = 'REVOKED' WHERE id = ?", first.id());

        assertThat(grants.findOpen(bookingId, consignee.id())).isEmpty();
        AccessGrant second = invite();
        grants.add(second);
        assertThat(grants.findOpen(bookingId, consignee.id()).orElseThrow().id())
                .isEqualTo(second.id());
    }

    @Test
    void 別の予約には同じ荷受人を招待できる() {
        grants.add(invite());

        grants.add(AccessGrant.invite(UUID.randomUUID(), consignee.id(), new UserId(UUID.randomUUID()), AT));

        assertThat(grants.findOpen(bookingId, consignee.id())).isPresent();
    }

    @Test
    void 期限切れにして版が合うときだけ更新する() {
        AccessGrant grant = invite();
        grants.add(grant);
        AccessGrant read = grants.findOpen(bookingId, consignee.id()).orElseThrow();
        long readVersion = read.version();
        read.expire();

        assertThat(grants.update(read, readVersion + 1)).isFalse();
        assertThat(grants.update(read, readVersion)).isTrue();

        assertThat(grants.findOpen(bookingId, consignee.id())).isEmpty();
        assertThat(jdbc.queryForObject(
                        "SELECT status || ':' || version FROM identity.access_grant WHERE id = ?",
                        String.class,
                        grant.id()))
                .isEqualTo("EXPIRED:1");
    }

    // 同じトランザクションの中では MyBatis の 1 次キャッシュが同じ問い合わせを返すので、状況ごとにテストを分ける

    @Test
    void 企業に利用者がいなければ利用者がいないとする() {
        assertThat(directory.hasActiveUser(consignee.id())).isFalse();
    }

    @Test
    void 利用停止の利用者だけなら利用者がいないとする() {
        insertUser(consignee, "SUSPENDED");

        assertThat(directory.hasActiveUser(consignee.id())).isFalse();
    }

    @Test
    void 利用中の利用者がいる企業だけ利用者がいるとする() {
        insertUser(consignee, "SUSPENDED");
        insertUser(consignee, "ACTIVE");

        assertThat(directory.hasActiveUser(consignee.id())).isTrue();
        assertThat(directory.hasActiveUser(shipper.id())).isFalse();
    }

    @Test
    void 無効な企業の利用者は利用者がいないとする() {
        Company inactive = Company.of(new CompanyId(UUID.randomUUID()), "無効な荷受人", CompanyKind.CONSIGNEE, false);
        companies.add(inactive);
        insertUser(inactive, "ACTIVE");

        assertThat(directory.hasActiveUser(inactive.id())).isFalse();
    }

    @Test
    void 受諾すると受諾した利用者と時刻が残り許可のIDから読み直せる() {
        AccessGrant grant = invite();
        grants.add(grant);
        AccessGrant read = grants.findById(grant.id()).orElseThrow();
        long readVersion = read.version();
        UserId accepted = insertUser(consignee, "ACTIVE");
        UtcInstant at = new UtcInstant(AT.instant().plusSeconds(120));
        read.accept(accepted, at);

        assertThat(grants.update(read, readVersion)).isTrue();

        AccessGrant after = grants.findById(grant.id()).orElseThrow();
        assertThat(after.status()).isEqualTo(AccessGrantStatus.ACTIVE);
        assertThat(after.consigneeUserId()).contains(accepted);
        assertThat(after.acceptedAt()).contains(at);
        assertThat(after.version()).isEqualTo(readVersion + 1);
    }

    @Test
    void 存在しない許可は空で荷受人企業の開いた許可は新しい順に返る() {
        assertThat(grants.findById(UUID.randomUUID())).isEmpty();
        AccessGrant older = invite();
        grants.add(older);
        AccessGrant newer = AccessGrant.invite(
                UUID.randomUUID(),
                consignee.id(),
                new UserId(UUID.randomUUID()),
                new UtcInstant(AT.instant().plusSeconds(60)));
        grants.add(newer);
        grants.add(AccessGrant.invite(UUID.randomUUID(), shipper.id(), new UserId(UUID.randomUUID()), AT));

        assertThat(grants.findOpenByConsigneeCompany(consignee.id()))
                .extracting(AccessGrant::id)
                .containsExactly(newer.id(), older.id());
    }

    @Test
    void 取り消すと取り消した利用者と時刻が残り開いた許可でなくなり新しく招待できる() {
        AccessGrant grant = invite();
        grants.add(grant);
        AccessGrant read = grants.findById(grant.id()).orElseThrow();
        long readVersion = read.version();
        UserId by = insertUser(shipper, "ACTIVE");
        UtcInstant at = new UtcInstant(AT.instant().plusSeconds(300));
        read.revoke(by, at);

        assertThat(grants.update(read, readVersion)).isTrue();

        AccessGrant after = grants.findById(grant.id()).orElseThrow();
        assertThat(after.status()).isEqualTo(AccessGrantStatus.REVOKED);
        assertThat(after.revokedBy()).contains(by);
        assertThat(after.revokedAt()).contains(at);
        assertThat(after.version()).isEqualTo(readVersion + 1);
        assertThat(grants.findOpen(bookingId, consignee.id())).isEmpty();
        assertThat(grants.findOpenByConsigneeCompany(consignee.id())).isEmpty();
        grants.add(invite());
        assertThat(grants.findOpen(bookingId, consignee.id())).isPresent();
    }

    @Test
    void 取り消された許可のうち最新のものだけを返し_開いた許可とほかの荷受人企業の許可は返さない() {
        assertThat(grants.findLatestRevoked(bookingId, consignee.id())).isEmpty();
        AccessGrant first = invite();
        grants.add(first);
        assertThat(grants.findLatestRevoked(bookingId, consignee.id())).isEmpty();

        revoke(first, 300);
        AccessGrant second = invite();
        grants.add(second);
        assertThat(grants.findLatestRevoked(bookingId, consignee.id())
                        .orElseThrow()
                        .id())
                .isEqualTo(first.id());

        revoke(second, 600);
        assertThat(grants.findLatestRevoked(bookingId, consignee.id())
                        .orElseThrow()
                        .id())
                .isEqualTo(second.id());
        assertThat(grants.findLatestRevoked(UUID.randomUUID(), consignee.id())).isEmpty();
        assertThat(grants.findLatestRevoked(bookingId, shipper.id())).isEmpty();
    }

    private void revoke(AccessGrant grant, long seconds) {
        AccessGrant read = grants.findById(grant.id()).orElseThrow();
        long version = read.version();
        read.revoke(insertUser(shipper, "ACTIVE"), new UtcInstant(AT.instant().plusSeconds(seconds)));
        assertThat(grants.update(read, version)).isTrue();
    }

    @Test
    void 受諾が先に確定していれば古い版の取消しは更新できず読み直した許可を取り消せる() {
        AccessGrant grant = invite();
        grants.add(grant);
        AccessGrant stale = grants.findById(grant.id()).orElseThrow();
        long staleVersion = stale.version();
        AccessGrant accepting = grants.findById(grant.id()).orElseThrow();
        accepting.accept(
                insertUser(consignee, "ACTIVE"), new UtcInstant(AT.instant().plusSeconds(60)));
        assertThat(grants.update(accepting, staleVersion)).isTrue();

        stale.revoke(insertUser(shipper, "ACTIVE"), new UtcInstant(AT.instant().plusSeconds(120)));
        assertThat(grants.update(stale, staleVersion)).isFalse();

        AccessGrant latest = grants.findById(grant.id()).orElseThrow();
        assertThat(latest.status()).isEqualTo(AccessGrantStatus.ACTIVE);
        long latestVersion = latest.version();
        latest.revoke(insertUser(shipper, "ACTIVE"), new UtcInstant(AT.instant().plusSeconds(180)));
        assertThat(grants.update(latest, latestVersion)).isTrue();
        assertThat(grants.findById(grant.id()).orElseThrow().status()).isEqualTo(AccessGrantStatus.REVOKED);
    }

    @Test
    void 利用中の利用者の連絡先だけを返す() {
        insertUser(consignee, "SUSPENDED");
        insertUser(consignee, "ACTIVE");

        assertThat(directory.activeUsers(consignee.id())).hasSize(1);
        assertThat(directory.activeUsers(shipper.id())).isEmpty();
    }

    @Test
    void 参照許可の表には削除禁止の印がある() {
        assertThat(jdbc.queryForObject("SELECT obj_description('identity.access_grant'::regclass)", String.class))
                .contains("[no-delete]");
    }
}
