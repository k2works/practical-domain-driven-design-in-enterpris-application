package com.example.cargotracker.externaldata.domain.model.aggregates;

import com.example.cargotracker.externaldata.domain.model.valueobjects.Classification;
import com.example.cargotracker.externaldata.domain.model.valueobjects.PhysicalLineRange;
import com.example.cargotracker.externaldata.domain.model.valueobjects.UndecidedRecord;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * メモリ上の受信記録のリポジトリ（テスト用。Bolt 39b）。追記と数えることと、取込の隔離を読むこと（Bolt 39c3）と、判断を待つ隔離を読み数えること
 * （Bolt 39d。メモリの取込と外部原本のリポジトリを結ぶ）と、取込の判断を待つキーのない隔離を読み数えること（Bolt 39d2b）だけを持つ。
 */
public class InMemoryReceivedRecordRepository implements ReceivedRecordRepository {

    private final List<ReceivedRecord> records = new CopyOnWriteArrayList<>();
    private final InMemoryIngestionRepository ingestions;
    private final InMemoryExternalRecordRepository externalRecords;
    private final InMemoryReceivedRecordDecisionRepository decisions;

    /** 判断を書かない呼び手（取込のテストと受入シナリオ）の組み立て。判断の表は空のまま。 */
    public InMemoryReceivedRecordRepository(
            InMemoryIngestionRepository ingestions, InMemoryExternalRecordRepository externalRecords) {
        this(ingestions, externalRecords, new InMemoryReceivedRecordDecisionRepository());
    }

    /** 判断のある隔離を判断を待つ隔離から除くため、メモリの判断のリポジトリを受け取る（Bolt 39d2）。 */
    public InMemoryReceivedRecordRepository(
            InMemoryIngestionRepository ingestions,
            InMemoryExternalRecordRepository externalRecords,
            InMemoryReceivedRecordDecisionRepository decisions) {
        this.ingestions = Objects.requireNonNull(ingestions, "ingestions");
        this.externalRecords = Objects.requireNonNull(externalRecords, "externalRecords");
        this.decisions = Objects.requireNonNull(decisions, "decisions");
    }

    /** 受信記録の外部原本（ポートの外。メモリの採用値のリポジトリがこの外部 ID の採用値を絞る。Bolt 39h）。キーのない隔離は空。 */
    public Optional<ExternalRecord> externalRecordOf(ReceivedRecord receivedRecord) {
        return Optional.ofNullable(receivedRecord.externalRecordId()).flatMap(externalRecords::findById);
    }

    @Override
    public void add(ReceivedRecord receivedRecord) {
        records.add(Objects.requireNonNull(receivedRecord, "receivedRecord"));
    }

    @Override
    public int countByIngestionAndClassification(UUID ingestionId, Classification classification) {
        return (int) records.stream()
                .filter(receivedRecord -> receivedRecord.ingestionId().equals(ingestionId))
                .filter(receivedRecord -> receivedRecord.classification() == classification)
                .count();
    }

    /**
     * 範囲のないものを先に行の範囲の始まりの順、同じなら受信記録 ID の順（SQL の {@code ORDER BY first_line_number NULLS FIRST, id} と同じ
     * 順。ID は DB と同じく文字列の表現の順で比べる）。取込の隔離の照会とまとめての却下の対象の照会（Bolt 39d2b）が使う。
     */
    private static final Comparator<ReceivedRecord> LINE_ORDER = Comparator.comparing(
                    ReceivedRecord::lineRange, Comparator.nullsFirst(Comparator.comparingInt(PhysicalLineRange::first)))
            .thenComparing(receivedRecord -> receivedRecord.id().toString());

    @Override
    public List<ReceivedRecord> quarantinesAndDiscrepanciesOf(UUID ingestionId, int limit) {
        return records.stream()
                .filter(receivedRecord -> receivedRecord.ingestionId().equals(ingestionId))
                .filter(receivedRecord -> receivedRecord.classification() == Classification.QUARANTINED
                        || receivedRecord.classification() == Classification.DISCREPANCY)
                .sorted(LINE_ORDER)
                .limit(limit)
                .toList();
    }

    /**
     * 判断を待つ隔離（Bolt 39d）。メモリの取込のリポジトリと結び（取込のない受信記録は落ちる）、外部原本の外部 ID・外部版を引く。SQL の
     * {@code ORDER BY i.ingested_at DESC, r.ingestion_id, r.first_line_number NULLS FIRST, r.id} と同じ順（UUID は DB と同じく文字列の表現の
     * 順で比べる）。メモリの判断のリポジトリに判断のある隔離は除く（Bolt 39d2）。
     */
    @Override
    public List<UndecidedRecord> undecidedRecords(UUID ingestionIdOrNull, int offset, int limit) {
        return undecided(ingestionIdOrNull)
                .sorted(Comparator.comparing(UndecidedRecord::ingestedAt)
                        .reversed()
                        .thenComparing(quarantine -> quarantine.ingestionId().toString())
                        .thenComparing(
                                UndecidedRecord::lineRange,
                                Comparator.nullsFirst(Comparator.comparingInt(PhysicalLineRange::first)))
                        .thenComparing(
                                quarantine -> quarantine.receivedRecordId().toString()))
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public int countUndecidedRecords(UUID ingestionIdOrNull) {
        return (int) undecided(ingestionIdOrNull).count();
    }

    @Override
    public int countUndecidedRecordsClassifiedAtOrBefore(java.time.Instant threshold) {
        return (int) undecided(null)
                .filter(undecided -> !undecidedClassifiedAt(undecided).isAfter(threshold))
                .count();
    }

    private java.time.Instant undecidedClassifiedAt(UndecidedRecord undecided) {
        return records.stream()
                .filter(receivedRecord -> receivedRecord.id().equals(undecided.receivedRecordId()))
                .findFirst()
                .orElseThrow()
                .classifiedAt();
    }

    /** メモリの受信記録はどれも取込 ID を持つ（取込のない受信記録を持てない）。 */
    @Override
    public Optional<ReceivedRecord> findById(UUID id) {
        return records.stream()
                .filter(receivedRecord -> receivedRecord.id().equals(id))
                .findFirst();
    }

    @Override
    public Optional<UndecidedRecord> undecidedRecord(UUID receivedRecordId) {
        return undecided(null)
                .filter(quarantine -> quarantine.receivedRecordId().equals(receivedRecordId))
                .findFirst();
    }

    /**
     * その取込の判断を待つキーのない隔離（Bolt 39d2b）。判断を待つ隔離と同じく取込のリポジトリと結び、外部原本を持たないものに絞って、
     * {@link #quarantinesAndDiscrepanciesOf} と同じ順に並べる。
     */
    @Override
    public List<ReceivedRecord> undecidedKeylessQuarantinesOf(UUID ingestionId) {
        Objects.requireNonNull(ingestionId, "ingestionId");
        return records.stream()
                .filter(receivedRecord -> receivedRecord.ingestionId().equals(ingestionId))
                .filter(receivedRecord -> receivedRecord.classification() == Classification.QUARANTINED)
                .filter(receivedRecord -> receivedRecord.externalRecordId() == null)
                .filter(receivedRecord -> !decisions.existsFor(receivedRecord.id()))
                .filter(receivedRecord -> ingestions.findById(ingestionId).isPresent())
                .sorted(LINE_ORDER)
                .toList();
    }

    @Override
    public int countUndecidedKeylessQuarantines(UUID ingestionId) {
        return undecidedKeylessQuarantinesOf(ingestionId).size();
    }

    @Override
    public List<ReceivedRecord> ofDataSourceAcquiredBetween(
            UUID dataSourceId, java.time.Instant from, java.time.Instant to) {
        return records.stream()
                .filter(receivedRecord -> receivedRecord.acquiredAt() != null)
                .filter(receivedRecord -> !receivedRecord.acquiredAt().isBefore(from)
                        && !receivedRecord.acquiredAt().isAfter(to))
                .filter(receivedRecord -> ofDataSource(receivedRecord, dataSourceId))
                .sorted(Comparator.comparing(ReceivedRecord::acquiredAt)
                        .thenComparing(receivedRecord -> receivedRecord.id().toString()))
                .toList();
    }

    @Override
    public int countWithoutAcquiredTimeSince(UUID dataSourceId, java.time.Instant since) {
        return (int) records.stream()
                .filter(receivedRecord -> receivedRecord.acquiredAt() == null)
                .filter(receivedRecord -> ingestions
                        .findById(receivedRecord.ingestionId())
                        .filter(ingestion -> ingestion.dataSourceId().equals(dataSourceId))
                        .filter(ingestion -> !ingestion.ingestedAt().isBefore(since))
                        .isPresent())
                .count();
    }

    private boolean ofDataSource(ReceivedRecord receivedRecord, UUID dataSourceId) {
        return ingestions
                .findById(receivedRecord.ingestionId())
                .filter(ingestion -> ingestion.dataSourceId().equals(dataSourceId))
                .isPresent();
    }

    private Stream<UndecidedRecord> undecided(UUID ingestionIdOrNull) {
        return records.stream()
                .filter(receivedRecord -> receivedRecord.classification() == Classification.QUARANTINED
                        || receivedRecord.classification() == Classification.DISCREPANCY)
                .filter(receivedRecord -> !decisions.existsFor(receivedRecord.id()))
                .filter(receivedRecord -> ingestionIdOrNull == null
                        || receivedRecord.ingestionId().equals(ingestionIdOrNull))
                .flatMap(receivedRecord -> ingestions.findById(receivedRecord.ingestionId()).stream()
                        .map(ingestion -> undecided(receivedRecord, ingestion)));
    }

    private UndecidedRecord undecided(ReceivedRecord receivedRecord, Ingestion ingestion) {
        Optional<ExternalRecord> externalRecord = receivedRecord.externalRecordId() == null
                ? Optional.empty()
                : externalRecords.all().stream()
                        .filter(candidate -> candidate.id().equals(receivedRecord.externalRecordId()))
                        .findFirst();
        return new UndecidedRecord(
                receivedRecord.id(),
                receivedRecord.classification(),
                ingestion.id(),
                ingestion.ingestedAt(),
                ingestion.dataSourceId(),
                receivedRecord.lineRange(),
                externalRecord.map(found -> found.key().externalId()).orElse(null),
                externalRecord.map(found -> found.key().externalVersion()).orElse(null),
                receivedRecord.classificationNote());
    }

    /** シナリオの開始時に消す（受入シナリオ。Bolt 39b）。 */
    public void clear() {
        records.clear();
    }

    /** 追記した受信記録（ポートの外。テストの確かめ）。追記の順。 */
    public List<ReceivedRecord> all() {
        return List.copyOf(records);
    }
}
