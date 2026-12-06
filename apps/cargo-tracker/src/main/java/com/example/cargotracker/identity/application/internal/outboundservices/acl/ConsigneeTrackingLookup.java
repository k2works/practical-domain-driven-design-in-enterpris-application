package com.example.cargotracker.identity.application.internal.outboundservices.acl;

import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking.DisclosedMilestone;
import com.example.cargotracker.tracking.interfaces.api.ConsigneeTrackingDisclosure;
import com.example.cargotracker.tracking.interfaces.api.ConsigneeTrackingQuery;
import java.util.Optional;
import java.util.UUID;

/**
 * 荷受人に見せる追跡の項目。腐敗防止層で、追跡の公開 API（{@link ConsigneeTrackingQuery}）を呼び、結果の型をこの層の外に出さない
 * （ADR-017。US-19 AC2。W14 の Bolt 91）。参照許可の確かめは呼び手が行う。
 */
public class ConsigneeTrackingLookup {

    private final ConsigneeTrackingQuery query;

    public ConsigneeTrackingLookup(ConsigneeTrackingQuery query) {
        this.query = query;
    }

    /** 予約の追跡の項目を引く。追跡がまだなければ空。 */
    public Optional<DisclosedTracking> find(UUID bookingId) {
        return query.findByBookingId(bookingId).map(ConsigneeTrackingLookup::disclosed);
    }

    private static DisclosedTracking disclosed(ConsigneeTrackingDisclosure disclosure) {
        return new DisclosedTracking(
                disclosure.trackingNumber(),
                disclosure.estimatedArrival(),
                disclosure.currentStatus(),
                disclosure.milestones().stream()
                        .map(milestone ->
                                new DisclosedMilestone(milestone.kind(), milestone.location(), milestone.occurredAt()))
                        .toList(),
                disclosure.lastUpdatedAt(),
                disclosure.underReview(),
                disclosure.freshnessExceeded(),
                disclosure.nextUpdateAt());
    }
}
