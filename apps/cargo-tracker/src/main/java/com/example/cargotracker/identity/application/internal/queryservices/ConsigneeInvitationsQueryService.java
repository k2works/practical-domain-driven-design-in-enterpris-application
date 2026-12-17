package com.example.cargotracker.identity.application.internal.queryservices;

import com.example.cargotracker.identity.application.internal.outboundservices.acl.ConsigneeTrackingLookup;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrantRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * 荷受人の招待の画面（C-12）に要る値の照会（US-19 AC2。W14 の Bolt 91）。自分の企業への招待と許可を返し、受諾済みの許可には、開示範囲
 * （{@code DisclosureScope}）の追跡の項目を添える。別の企業の許可は中身を返さず、存在しない許可と区別して呼び手に渡す（試行の記録のため。
 * BR-07）。受諾の前の招待には、予約の情報を添えない。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code IdentityConfiguration} が担う。
 */
@Service
public class ConsigneeInvitationsQueryService {

    private final AccessGrantRepository grants;
    private final ConsigneeTrackingLookup tracking;
    private final Clock clock;

    public ConsigneeInvitationsQueryService(
            AccessGrantRepository grants, ConsigneeTrackingLookup tracking, Clock clock) {
        this.grants = grants;
        this.tracking = tracking;
        this.clock = clock;
    }

    /** 自分の企業への招待と許可の一覧。 */
    public ConsigneeInvitationsView list(AuthenticatedActor actor) {
        if (!actor.hasRole(Role.CONSIGNEE)) {
            return new ConsigneeInvitationsView.Forbidden();
        }
        UtcInstant now = new UtcInstant(clock.instant());
        List<AccessGrant> found = grants.findOpenByConsigneeCompany(actor.companyId());
        List<UUID> expired = found.stream()
                .filter(grant -> grant.isExpiredInvitation(now))
                .map(AccessGrant::id)
                .toList();
        return new ConsigneeInvitationsView.Listing(found, expired);
    }

    /** 招待の詳細。受諾済みなら、開示範囲の追跡の項目を添える。 */
    public ConsigneeInvitationsView detail(AuthenticatedActor actor, UUID grantId) {
        if (!actor.hasRole(Role.CONSIGNEE)) {
            return new ConsigneeInvitationsView.Forbidden();
        }
        Optional<AccessGrant> found = grants.findById(grantId);
        if (found.isEmpty()) {
            return new ConsigneeInvitationsView.NotFound();
        }
        AccessGrant grant = found.get();
        if (!grant.consigneeCompanyId().equals(actor.companyId())) {
            return new ConsigneeInvitationsView.OutOfScope();
        }
        UtcInstant now = new UtcInstant(clock.instant());
        Optional<DisclosedTracking> disclosed =
                grant.status() == AccessGrantStatus.ACTIVE ? tracking.find(grant.bookingId()) : Optional.empty();
        return new ConsigneeInvitationsView.Detail(grant, grant.isExpiredInvitation(now), disclosed);
    }
}
