package com.example.cargotracker.tracking.interfaces.api.internal;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.at;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.schedule;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.acceptance.MutableClock;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.tracking.acceptance.InMemoryTrackingRecordRepository;
import com.example.cargotracker.tracking.application.internal.queryservices.ConsigneeTrackingQueryService;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.rules.FreshnessPolicy;
import com.example.cargotracker.tracking.domain.model.valueobjects.CustomerTrackingView;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingStatus;
import com.example.cargotracker.tracking.interfaces.api.ConsigneeTrackingDisclosure;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 荷受人に見せる追跡の項目の公開 API（US-19 AC2。BR-07。W14 の Bolt 91）。予約単位で、到着予定・現在状態・主要実績・最終更新時刻だけを返す。 */
class ConsigneeTrackingQueryAdapterTest {

    private final InMemoryTrackingRecordRepository repository = new InMemoryTrackingRecordRepository();
    private final MutableClock clock = new MutableClock();
    private final ConsigneeTrackingQueryAdapter adapter = new ConsigneeTrackingQueryAdapter(
            new ConsigneeTrackingQueryService(repository, clock, new FreshnessPolicy(Duration.ofHours(36))));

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
    void 確認中でも鮮度超過でもない追跡は案内の項目を立てず_次回の更新だけを返す() {
        UUID bookingId = started("CTAAAAAAAAAAAB");
        clock.setInstant(at("2026-11-01T06:00:00Z").instant());

        ConsigneeTrackingDisclosure disclosure =
                adapter.findByBookingId(bookingId).orElseThrow();

        assertThat(disclosure.underReview()).isFalse();
        assertThat(disclosure.freshnessExceeded()).isFalse();
        assertThat(disclosure.nextUpdateAt())
                .contains(at("2026-11-01T00:00:00Z").instant());
    }

    @Test
    void 次の予定の実績から36時間を過ぎると鮮度超過を返す() {
        UUID bookingId = started("CTAAAAAAAAAAAB");
        clock.setInstant(at("2026-11-02T12:00:00Z").instant());

        assertThat(adapter.findByBookingId(bookingId).orElseThrow().freshnessExceeded())
                .isTrue();
    }

    @Test
    void 確認中の現在状態は確認中の案内になる() {
        ConsigneeTrackingDisclosure disclosure =
                ConsigneeTrackingQueryAdapter.disclosure(view(TrackingStatus.UNDER_REVIEW, false, true));

        assertThat(disclosure.underReview()).isTrue();
        assertThat(disclosure.freshnessExceeded()).isTrue();
        assertThat(disclosure.currentStatus()).isEqualTo("確認中");
    }

    @Test
    void 取り消された予約には確認中と鮮度超過の案内を出さず_次回の更新も返さない() {
        ConsigneeTrackingDisclosure disclosure =
                ConsigneeTrackingQueryAdapter.disclosure(view(TrackingStatus.UNDER_REVIEW, true, true));

        assertThat(disclosure.underReview()).isFalse();
        assertThat(disclosure.freshnessExceeded()).isFalse();
        assertThat(disclosure.nextUpdateAt()).isEmpty();
    }

    private static CustomerTrackingView view(TrackingStatus status, boolean cancelled, boolean freshnessExceeded) {
        return new CustomerTrackingView(
                new TrackingNumber("CTAAAAAAAAAAAB"),
                status,
                at("2026-11-15T00:00:00Z"),
                at("2026-11-15T00:00:00Z"),
                Optional.empty(),
                schedule().legs(),
                List.of(),
                Optional.of(at("2026-11-01T00:00:00Z")),
                freshnessExceeded,
                cancelled);
    }

    @Test
    void 追跡のない予約は空() {
        assertThat(adapter.findByBookingId(UUID.randomUUID())).isEmpty();
    }
}
