package com.example.cargotracker.tracking.acceptance;

import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.tracking.domain.model.aggregates.ConcurrentTrackingRecordUpdateException;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackedBookingStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingRecordSummary;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * メモリ上の追跡記録のリポジトリ（業務ルール層の受入シナリオと単体テスト。Bolt 25）。追跡記録は不変なので保存したインスタンスを返す（T-61）。
 * 予約 ID の一意（T-INV-11）と追跡番号の一意は、PostgreSQL の一意制約と同じく保存のときに守る。
 */
public class InMemoryTrackingRecordRepository implements TrackingRecordRepository {

    private final Map<UUID, TrackingRecord> byBookingId = new LinkedHashMap<>();

    @Override
    public synchronized void save(TrackingRecord trackingRecord) {
        boolean sameTrackingNumber = byBookingId.values().stream()
                .anyMatch(saved -> saved.trackingNumber().equals(trackingRecord.trackingNumber()));
        if (byBookingId.containsKey(trackingRecord.bookingId()) || sameTrackingNumber) {
            throw new IllegalStateException("予約ごとに追跡記録は 1 件: " + trackingRecord.bookingId());
        }
        byBookingId.put(trackingRecord.bookingId(), trackingRecord);
    }

    /**
     * PostgreSQL と同じく、保存されている版が読み込んだときの版と同じときだけ置き換え、版を 1 増やす（Bolt 26b）。追跡記録は不変なので、
     * 版を増やした追跡記録を組み立て直して置く（写しは要らない）。
     */
    @Override
    public synchronized void update(TrackingRecord trackingRecord) {
        TrackingRecord saved = byBookingId.get(trackingRecord.bookingId());
        if (saved == null || saved.aggregateVersion() != trackingRecord.aggregateVersion()) {
            throw new ConcurrentTrackingRecordUpdateException(
                    trackingRecord.trackingNumber(), trackingRecord.aggregateVersion());
        }
        byBookingId.put(
                trackingRecord.bookingId(),
                TrackingRecord.reconstitute(
                        trackingRecord.trackingNumber(),
                        trackingRecord.bookingId(),
                        trackingRecord.shipperCompanyId(),
                        trackingRecord.consigneeCompanyId(),
                        trackingRecord.bookingStatus(),
                        trackingRecord.schedule(),
                        trackingRecord.currentStatus(),
                        trackingRecord.statusBasisMilestoneNo(),
                        trackingRecord.underReviewReason(),
                        new com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneLog(
                                trackingRecord.recordedMilestones(),
                                trackingRecord.draftRevisions(),
                                trackingRecord.corrections()),
                        trackingRecord.originalEta(),
                        trackingRecord.latestEta(),
                        trackingRecord.latestEstimateBasis(),
                        trackingRecord.lastAcquiredAt(),
                        trackingRecord.nextExpectedAt(),
                        trackingRecord.voyageArrival(),
                        trackingRecord.startedAt(),
                        trackingRecord.aggregateVersion() + 1));
    }

    @Override
    public synchronized Optional<TrackingRecord> findByBookingId(UUID bookingId) {
        return Optional.ofNullable(byBookingId.get(bookingId));
    }

    @Override
    public synchronized Optional<TrackingRecord> findByTrackingNumber(TrackingNumber trackingNumber) {
        return byBookingId.values().stream()
                .filter(saved -> saved.trackingNumber().equals(trackingNumber))
                .findFirst();
    }

    /** メモリの実装は押さえる行がないので読むだけ（全メソッドが同期する。Bolt 39g）。 */
    @Override
    public synchronized Optional<TrackingRecord> findByTrackingNumberForUpdate(TrackingNumber trackingNumber) {
        return findByTrackingNumber(trackingNumber);
    }

    /** 案件番号で読む（Bolt 85）。 */
    @Override
    public synchronized Optional<TrackingRecord> findByRoutingCaseNumber(String routingCaseNumber) {
        return findByRoutingCaseNumberForUpdate(routingCaseNumber);
    }

    /** 行のロックはない。案件番号で引く（Bolt 84-3）。 */
    @Override
    public synchronized Optional<TrackingRecord> findByRoutingCaseNumberForUpdate(String routingCaseNumber) {
        return byBookingId.values().stream()
                .filter(saved -> saved.schedule().routingCaseNumber().equals(routingCaseNumber))
                .findFirst();
    }

    /** 期待版で版を 1 進め、置き換えた予定の追跡記録を保存する（Bolt 84-3。実績は変わらないので update と同じ形で足りる）。 */
    @Override
    public synchronized void saveScheduleReassignment(TrackingRecord trackingRecord) {
        update(trackingRecord);
    }

    /** PostgreSQL の照会と同じく、その航海が最後の区間の追跡番号を追跡番号の順に返す（Bolt 39g4b）。 */
    @Override
    public synchronized List<TrackingNumber> findTrackingNumbersByFinalLegVoyage(String voyageNumber) {
        return byBookingId.values().stream()
                .filter(saved ->
                        saved.schedule().legs().getLast().voyageNumber().equals(voyageNumber))
                .map(TrackingRecord::trackingNumber)
                .sorted(Comparator.comparing(TrackingNumber::value))
                .toList();
    }

    /** PostgreSQL の照会と同じく、荷主企業で絞る（他社は空。Bolt 27）。 */
    @Override
    public synchronized Optional<TrackingRecord> findByTrackingNumber(
            TrackingNumber trackingNumber, CompanyId shipperCompanyId) {
        return findByTrackingNumber(trackingNumber)
                .filter(saved -> saved.shipperCompanyId().equals(shipperCompanyId));
    }

    /** PostgreSQL の照会と同じく、荷主企業で絞って追跡の開始時刻の新しい順に上限まで返す（Bolt 27）。 */
    @Override
    public synchronized List<TrackingRecordSummary> findRecentSummariesByShipper(
            CompanyId shipperCompanyId, int limit) {
        return summaries(
                byBookingId.values().stream()
                        .filter(saved -> saved.shipperCompanyId().equals(shipperCompanyId)),
                limit,
                false);
    }

    /** PostgreSQL の照会と同じく、追跡の開始時刻の新しい順（同じ時刻なら追跡番号の順）に上限まで返す（Bolt 26）。 */
    @Override
    public synchronized List<TrackingRecordSummary> findRecentSummaries(Set<CompanyId> shipperCompanyIds, int limit) {
        return summaries(
                byBookingId.values().stream().filter(saved -> shipperCompanyIds.contains(saved.shipperCompanyId())),
                limit,
                true);
    }

    private static boolean hasPendingCorrection(TrackingRecord saved) {
        return saved.corrections().stream()
                .anyMatch(com.example.cargotracker.tracking.domain.model.entities.Correction::isPending);
    }

    /** 社内の一覧は PostgreSQL の照会と同じく、訂正の承認待ちがある追跡を先にする（Bolt 74）。 */
    private static List<TrackingRecordSummary> summaries(Stream<TrackingRecord> records, int limit, boolean staff) {
        Comparator<TrackingRecord> pendingFirst =
                Comparator.comparing((TrackingRecord saved) -> !(staff && hasPendingCorrection(saved)));
        return records.sorted(pendingFirst
                        .thenComparing(Comparator.comparing((TrackingRecord saved) ->
                                        saved.startedAt().instant())
                                .reversed())
                        .thenComparing(saved -> saved.trackingNumber().value()))
                .limit(limit)
                .map(saved -> new TrackingRecordSummary(
                        saved.trackingNumber(),
                        saved.currentStatus(),
                        saved.originalEta(),
                        saved.latestEta(),
                        saved.lastAcquiredAt(),
                        saved.nextExpectedAt(),
                        saved.startedAt(),
                        saved.bookingStatus() == TrackedBookingStatus.CANCELLED,
                        staff && hasPendingCorrection(saved)))
                .toList();
    }

    public synchronized List<TrackingRecord> all() {
        return List.copyOf(byBookingId.values());
    }

    public synchronized void clear() {
        byBookingId.clear();
    }

    /** {@code update} と同じく期待版で置き換えて版を増やす（Bolt 65）。 */
    @Override
    public synchronized void saveBookingStatus(TrackingRecord trackingRecord) {
        update(trackingRecord);
    }
}
