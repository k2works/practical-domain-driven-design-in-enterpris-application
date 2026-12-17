package com.example.cargotracker.tracking.application.internal.queryservices;

import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.rules.FreshnessPolicy;
import com.example.cargotracker.tracking.domain.model.valueobjects.CustomerTrackingView;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 荷受人に見せる追跡の照会（US-19 AC2。BR-07。W14 の Bolt 91）。予約から追跡記録を引き、荷主向けの照会と同じ顧客向けの表示
 * （{@link CustomerTrackingView}。内部の項目を持たない）を返す。参照許可の確かめは呼び手（アクセス・監査）が持つ。
 */
@Service
public class ConsigneeTrackingQueryService {

    private final TrackingRecordRepository repository;
    private final Clock clock;
    private final FreshnessPolicy freshness;

    public ConsigneeTrackingQueryService(TrackingRecordRepository repository, Clock clock, FreshnessPolicy freshness) {
        this.repository = repository;
        this.clock = clock;
        this.freshness = freshness;
    }

    /** 予約の追跡の顧客向けの表示。鮮度超過は読むときの判定（荷主向けの照会と同じ。FRS-02。US-10 AC5）。追跡がまだなければ空。 */
    @Transactional(readOnly = true)
    public Optional<CustomerTrackingView> findByBookingId(UUID bookingId) {
        UtcInstant judgedAt = new UtcInstant(clock.instant());
        return repository
                .findByBookingId(bookingId)
                .map(found -> found.customerView()
                        .withFreshnessExceeded(freshness.exceeded(found.nextExpectedAt(), judgedAt)));
    }
}
