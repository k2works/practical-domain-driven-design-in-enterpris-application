package com.example.cargotracker.identity.application.internal.queryservices;

import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 荷受人の招待の画面（C-12）に要る値の照会の結果（US-19 AC2。W14 の Bolt 91）。
 */
public sealed interface ConsigneeInvitationsView {

    /**
     * 自分の企業への招待と許可の一覧。
     *
     * @param grants 招待中か受諾済みの許可（招待の新しい順）
     * @param expired 受諾されないまま有効期間を過ぎた許可の ID
     */
    record Listing(List<AccessGrant> grants, List<java.util.UUID> expired) implements ConsigneeInvitationsView {
        public Listing {
            grants = List.copyOf(grants);
            expired = List.copyOf(expired);
        }
    }

    /**
     * 招待の詳細。受諾済みなら開示範囲の追跡の項目を持つ。
     *
     * @param grant 許可
     * @param expired 受諾されないまま有効期間を過ぎたか
     * @param tracking 受諾済みの許可の、開示した追跡。受諾前・追跡がまだなければ空
     */
    record Detail(AccessGrant grant, boolean expired, Optional<DisclosedTracking> tracking)
            implements ConsigneeInvitationsView {
        public Detail {
            Objects.requireNonNull(grant, "grant");
            Objects.requireNonNull(tracking, "tracking");
        }
    }

    /** 許可がない。 */
    record NotFound() implements ConsigneeInvitationsView {}

    /** 別の企業の許可。試行の記録は呼び手が行う。 */
    record OutOfScope() implements ConsigneeInvitationsView {}

    /** 荷受人の役割でない。 */
    record Forbidden() implements ConsigneeInvitationsView {}
}
