package com.example.cargotracker.identity.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.identity.application.internal.outboundservices.acl.BookingPartyLookup;
import com.example.cargotracker.identity.application.internal.outboundservices.acl.ConsigneeTrackingLookup;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryResult.Attempt;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.aggregates.Company;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.CompanyKind;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.identity.domain.model.valueobjects.InvitableBooking;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 荷受人の追跡の照会と、永続化した参照許可（PostgreSQL。US-10 AC2・AC4。IA-INV-06。W14 の Bolt 93。決まり 8）。許可の状態を DB に書いたあと読み直して、
 * 受諾済み → 取消し → 招待し直しの順で、照会の結果が変わることを確かめる（許可を session や写しに持たないので、取消しの直後から拒否される）。
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ConsigneeTrackingInquiryIntegrationTest {

    private static final String NUMBER = "CTABCDEFGH2345";
    private static final UtcInstant AT = new UtcInstant(Instant.parse("2026-12-07T01:00:00Z"));

    @Autowired
    AccessGrantRepository grants;

    @Autowired
    CompanyRepository companies;

    @Autowired
    JdbcTemplate jdbc;

    private final BookingPartyLookup bookings = mock(BookingPartyLookup.class);
    private final ConsigneeTrackingLookup tracking = mock(ConsigneeTrackingLookup.class);

    private ConsigneeTrackingInquiryService service() {
        return new ConsigneeTrackingInquiryService(bookings, grants, tracking);
    }

    private UserId insertUser(Company company) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO identity.app_user"
                        + " (id, company_id, email, display_name, password_hash, status, version, created_at, updated_at)"
                        + " VALUES (?, ?, ?, '利用者', '{noop}x', 'ACTIVE', 0, now(), now())",
                id,
                company.id().value(),
                UUID.randomUUID() + "@example.com");
        return new UserId(id);
    }

    @Test
    void 受諾した許可は開示し_取り消すと直後から拒み取り消した許可として記録し_招待し直すと受諾まで拒む() {
        Company consignee = Company.of(new CompanyId(UUID.randomUUID()), "荷受人株式会社", CompanyKind.CONSIGNEE, true);
        Company shipper = Company.of(new CompanyId(UUID.randomUUID()), "荷主株式会社", CompanyKind.SHIPPER, true);
        companies.add(consignee);
        companies.add(shipper);
        UUID bookingId = UUID.randomUUID();
        given(bookings.find(NUMBER))
                .willReturn(Optional.of(new InvitableBooking(bookingId, NUMBER, shipper.id(), consignee.id())));
        given(tracking.find(bookingId))
                .willReturn(Optional.of(new DisclosedTracking(
                        NUMBER,
                        Instant.parse("2026-12-20T00:00:00Z"),
                        "輸送中",
                        List.of(),
                        Optional.empty(),
                        false,
                        false,
                        Optional.empty())));
        AuthenticatedActor actor = new AuthenticatedActor(
                insertUser(consignee), consignee.id(), Set.of(Role.CONSIGNEE), "荷受人 花子", "荷受人株式会社");

        AccessGrant grant = AccessGrant.invite(bookingId, consignee.id(), insertUser(shipper), AT);
        grants.add(grant);
        // 招待中のままは拒む
        assertThat(service().inquire(actor, NUMBER)).isEqualTo(unavailable(new Attempt.OnBooking(NUMBER)));

        AccessGrant read = grants.findById(grant.id()).orElseThrow();
        long version = read.version();
        read.accept(actor.userId(), AT);
        assertThat(grants.update(read, version)).isTrue();
        assertThat(service().inquire(actor, NUMBER)).isInstanceOf(ConsigneeTrackingInquiryResult.Disclosed.class);

        AccessGrant toRevoke = grants.findById(grant.id()).orElseThrow();
        long revokeVersion = toRevoke.version();
        toRevoke.revoke(insertUser(shipper), new UtcInstant(AT.instant().plusSeconds(60)));
        assertThat(grants.update(toRevoke, revokeVersion)).isTrue();
        // 取消しの直後の照会から拒む（許可を DB から引くので、ログイン中の荷受人も同じ）
        assertThat(service().inquire(actor, NUMBER)).isEqualTo(unavailable(new Attempt.OnRevokedGrant(grant.id())));

        AccessGrant again = AccessGrant.invite(bookingId, consignee.id(), insertUser(shipper), AT);
        grants.add(again);
        assertThat(service().inquire(actor, NUMBER)).isEqualTo(unavailable(new Attempt.OnBooking(NUMBER)));

        AccessGrant acceptAgain = grants.findById(again.id()).orElseThrow();
        long againVersion = acceptAgain.version();
        acceptAgain.accept(actor.userId(), new UtcInstant(AT.instant().plusSeconds(120)));
        assertThat(grants.update(acceptAgain, againVersion)).isTrue();
        assertThat(service().inquire(actor, NUMBER)).isInstanceOf(ConsigneeTrackingInquiryResult.Disclosed.class);
    }

    private static ConsigneeTrackingInquiryResult unavailable(Attempt attempt) {
        return new ConsigneeTrackingInquiryResult.Unavailable(attempt);
    }
}
