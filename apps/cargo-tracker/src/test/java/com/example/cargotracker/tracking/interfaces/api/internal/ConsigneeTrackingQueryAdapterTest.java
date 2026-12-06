package com.example.cargotracker.tracking.interfaces.api.internal;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.at;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.schedule;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.tracking.acceptance.InMemoryTrackingRecordRepository;
import com.example.cargotracker.tracking.application.internal.queryservices.ConsigneeTrackingQueryService;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.tracking.interfaces.api.ConsigneeTrackingDisclosure;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 荷受人に見せる追跡の項目の公開 API（US-19 AC2。BR-07。W14 の Bolt 91）。予約単位で、到着予定・現在状態・主要実績・最終更新時刻だけを返す。 */
class ConsigneeTrackingQueryAdapterTest {

    private final InMemoryTrackingRecordRepository repository = new InMemoryTrackingRecordRepository();
    private final ConsigneeTrackingQueryAdapter adapter =
            new ConsigneeTrackingQueryAdapter(new ConsigneeTrackingQueryService(repository));

    private UUID started(String trackingNumber) {
        UUID bookingId = UUID.randomUUID();
        repository.save(TrackingRecord.start(
                        new TrackingNumber(trackingNumber),
                        bookingId,
                        new CompanyId(UUID.randomUUID()),
                        new CompanyId(UUID.randomUUID()),
                        schedule(),
                        at("2026-10-26T01:00:00Z"))
                .trackingRecord());
        return bookingId;
    }

    @Test
    void 予約の追跡の4項目を返す() {
        UUID bookingId = started("CTAAAAAAAAAAAB");

        ConsigneeTrackingDisclosure disclosure =
                adapter.findByBookingId(bookingId).orElseThrow();

        assertThat(disclosure.trackingNumber()).isEqualTo("CTAAAAAAAAAAAB");
        assertThat(disclosure.estimatedArrival())
                .isEqualTo(at("2026-11-15T00:00:00Z").instant());
        assertThat(disclosure.currentStatus()).isEqualTo("集荷予定");
        assertThat(disclosure.milestones()).isNotNull();
    }

    @Test
    void 追跡のない予約は空() {
        assertThat(adapter.findByBookingId(UUID.randomUUID())).isEmpty();
    }
}
