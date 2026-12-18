package com.example.cargotracker.tracking.interfaces.api.internal;

import com.example.cargotracker.tracking.application.internal.queryservices.ConsigneeTrackingQueryService;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingDisplayNames;
import com.example.cargotracker.tracking.domain.model.valueobjects.CustomerMilestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CustomerTrackingView;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingStatus;
import com.example.cargotracker.tracking.interfaces.api.ConsigneeTrackingDisclosure;
import com.example.cargotracker.tracking.interfaces.api.ConsigneeTrackingQuery;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * 追跡の公開 API（荷受人に見せる追跡の項目）のインバウンドアダプター（US-19 AC2。W14 の Bolt 91）。照会のサービスに委ね、顧客向けの表示から
 * 4 つの項目だけを公開 API の型に写す。追跡の型は公開 API の外に出さない。
 */
@Component
public class ConsigneeTrackingQueryAdapter implements ConsigneeTrackingQuery {

    private final ConsigneeTrackingQueryService queryService;

    public ConsigneeTrackingQueryAdapter(ConsigneeTrackingQueryService queryService) {
        this.queryService = queryService;
    }

    @Override
    public Optional<ConsigneeTrackingDisclosure> findByBookingId(UUID bookingId) {
        return queryService.findByBookingId(bookingId).map(ConsigneeTrackingQueryAdapter::disclosure);
    }

    /** 取り消された予約には、確認中と鮮度超過の案内と次回の更新を出さない（荷主向けの C-10 と同じ。Bolt 66-1）。 */
    static ConsigneeTrackingDisclosure disclosure(CustomerTrackingView view) {
        boolean live = !view.cancelled();
        return new ConsigneeTrackingDisclosure(
                view.trackingNumber().value(),
                view.latestEta().instant(),
                TrackingDisplayNames.status(view.currentStatus()),
                view.milestones().stream()
                        .map(ConsigneeTrackingQueryAdapter::milestone)
                        .toList(),
                view.lastAcquiredAt().map(at -> at.instant()),
                live && view.currentStatus() == TrackingStatus.UNDER_REVIEW,
                live && view.freshnessExceeded(),
                live ? view.nextExpectedAt().map(at -> at.instant()) : Optional.empty());
    }

    private static ConsigneeTrackingDisclosure.Milestone milestone(CustomerMilestone milestone) {
        return new ConsigneeTrackingDisclosure.Milestone(
                TrackingDisplayNames.kind(milestone.kind()),
                milestone.location().unLocode(),
                milestone.occurredAt().instant());
    }
}
