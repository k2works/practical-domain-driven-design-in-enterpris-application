package com.example.cargotracker.identity.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.cargotracker.identity.application.internal.outboundservices.acl.ConsigneeTrackingLookup;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 荷受人の招待の画面（C-12）に要る値の照会（US-19 AC2。W14 の Bolt 91）。受諾の前の招待には予約の情報を添えない。 */
class ConsigneeInvitationsQueryServiceTest {

    private static final CompanyId COMPANY = new CompanyId(UUID.randomUUID());
    private static final UtcInstant INVITED_AT = new UtcInstant(Instant.parse("2026-12-07T01:00:00Z"));
    private static final Instant NOW = Instant.parse("2026-12-08T01:00:00Z");

    private final AccessGrantRepository grants = mock(AccessGrantRepository.class);
    private final ConsigneeTrackingLookup tracking = mock(ConsigneeTrackingLookup.class);
    private final ConsigneeInvitationsQueryService service =
            new ConsigneeInvitationsQueryService(grants, tracking, Clock.fixed(NOW, ZoneOffset.UTC));

    private static AuthenticatedActor actor(CompanyId company, Role role) {
        return new AuthenticatedActor(new UserId(UUID.randomUUID()), company, Set.of(role), "荷受人 花子", "荷受人株式会社");
    }

    private static DisclosedTracking disclosed() {
        return new DisclosedTracking(
                "CTABCDEFGH2345",
                Instant.parse("2026-12-20T00:00:00Z"),
                "輸送中",
                List.of(),
                Optional.empty(),
                false,
                false,
                Optional.empty());
    }

    private AccessGrant stored(AccessGrant grant) {
        given(grants.findById(grant.id())).willReturn(Optional.of(grant));
        return grant;
    }

    @Test
    void 一覧は自分の企業の招待と許可を返し期限を過ぎた招待を示す() {
        AccessGrant fresh = AccessGrant.invite(UUID.randomUUID(), COMPANY, new UserId(UUID.randomUUID()), INVITED_AT);
        AccessGrant stale = AccessGrant.invite(
                UUID.randomUUID(),
                COMPANY,
                new UserId(UUID.randomUUID()),
                new UtcInstant(NOW.minus(AccessGrant.VALIDITY).minusSeconds(1)));
        given(grants.findOpenByConsigneeCompany(COMPANY)).willReturn(List.of(fresh, stale));

        ConsigneeInvitationsView view = service.list(actor(COMPANY, Role.CONSIGNEE));

        ConsigneeInvitationsView.Listing listing = (ConsigneeInvitationsView.Listing) view;
        assertThat(listing.grants()).containsExactly(fresh, stale);
        assertThat(listing.expired()).containsExactly(stale.id());
    }

    @Test
    void 荷受人の役割でなければ一覧も詳細も拒む() {
        assertThat(service.list(actor(COMPANY, Role.SHIPPER))).isInstanceOf(ConsigneeInvitationsView.Forbidden.class);
        assertThat(service.detail(actor(COMPANY, Role.SHIPPER), UUID.randomUUID()))
                .isInstanceOf(ConsigneeInvitationsView.Forbidden.class);
    }

    @Test
    void 受諾の前の招待の詳細には予約の追跡を添えない() {
        AccessGrant invited =
                stored(AccessGrant.invite(UUID.randomUUID(), COMPANY, new UserId(UUID.randomUUID()), INVITED_AT));

        ConsigneeInvitationsView view = service.detail(actor(COMPANY, Role.CONSIGNEE), invited.id());

        ConsigneeInvitationsView.Detail detail = (ConsigneeInvitationsView.Detail) view;
        assertThat(detail.tracking()).isEmpty();
        assertThat(detail.expired()).isFalse();
        verify(tracking, never()).find(invited.bookingId());
    }

    @Test
    void 受諾済みの許可の詳細には開示範囲の追跡を添える() {
        AccessGrant grant = AccessGrant.invite(UUID.randomUUID(), COMPANY, new UserId(UUID.randomUUID()), INVITED_AT);
        grant.accept(new UserId(UUID.randomUUID()), new UtcInstant(NOW));
        stored(grant);
        given(tracking.find(grant.bookingId())).willReturn(Optional.of(disclosed()));

        ConsigneeInvitationsView view = service.detail(actor(COMPANY, Role.CONSIGNEE), grant.id());

        assertThat(((ConsigneeInvitationsView.Detail) view).tracking()).contains(disclosed());
    }

    @Test
    void 別の企業の許可と存在しない許可を区別して返す() {
        AccessGrant other = stored(AccessGrant.invite(
                UUID.randomUUID(), new CompanyId(UUID.randomUUID()), new UserId(UUID.randomUUID()), INVITED_AT));

        assertThat(service.detail(actor(COMPANY, Role.CONSIGNEE), other.id()))
                .isInstanceOf(ConsigneeInvitationsView.OutOfScope.class);
        assertThat(service.detail(actor(COMPANY, Role.CONSIGNEE), UUID.randomUUID()))
                .isInstanceOf(ConsigneeInvitationsView.NotFound.class);
    }
}
