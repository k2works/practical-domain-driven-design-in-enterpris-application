package com.example.cargotracker.tracking.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 追跡の表（`tracking` スキーマ）の MyBatis のマッパー（Bolt 25。照会は Bolt 26）。SQL は自分のスキーマだけを参照する（AT-04）。
 */
@Mapper
public interface TrackingRecordMapper {

    void insertTrackingRecord(TrackingRecordRow row);

    void insertScheduledLeg(ScheduledLegRow row);

    /** 追跡記録の予定の区間をすべて消す（予定の置き換え。実績からの参照はない。Bolt 84-3）。 */
    void deleteScheduledLegs(@Param("trackingNumber") String trackingNumber);

    /** 案件番号の追跡記録の追跡番号を追跡番号の順に（行は押さえない。Bolt 85）。 */
    List<String> findTrackingNumbersByRoutingCaseNumber(@Param("routingCaseNumber") String routingCaseNumber);

    /** 案件番号の追跡記録の追跡番号（行を押さえる。なければ空。Bolt 84-3）。 */
    List<String> lockByRoutingCaseNumber(@Param("routingCaseNumber") String routingCaseNumber);

    /**
     * 予定の置き換えの更新（Bolt 84-3）。経路版番号と当初の到着予定と、導出し直した値を 1 回で書き、版を 1 増やす（表の CHECK が当初の到着予定と
     * 見込みの根拠の関係を守るため、2 回に分けない）。読み込んだときの版と違えば 0 件。
     */
    @SuppressWarnings("java:S107") // UPDATE の SET と WHERE の値を名前付きの引数で渡す（MyBatis の @Param）
    int updateTrackingSchedule(
            @Param("trackingNumber") String trackingNumber,
            @Param("expectedVersion") long expectedVersion,
            @Param("routeVersionNo") int routeVersionNo,
            @Param("originalEta") OffsetDateTime originalEta,
            @Param("latestEta") OffsetDateTime latestEta,
            @Param("latestEtaBasis") String latestEtaBasis,
            @Param("latestEtaBasisMilestoneNo") Integer latestEtaBasisMilestoneNo,
            @Param("lastAcquiredAt") OffsetDateTime lastAcquiredAt,
            @Param("nextExpectedAt") OffsetDateTime nextExpectedAt,
            @Param("voyageArrival") VoyageArrivalColumns voyageArrival,
            @Param("updatedAt") OffsetDateTime updatedAt);

    /**
     * 導出し直した現在状態と根拠の実績番号と確認中の理由（Bolt 39gc）を書き、版を 1 増やす（Bolt 26b）。航海の到着予定と順の鍵の 4 列（Bolt 39g4b）と見込みの根拠の
     * 2 列（Bolt 39g4c）も書く。読み込んだときの
     * 版と違えば 0 件。
     */
    @SuppressWarnings("java:S107") // UPDATE の SET と WHERE の値を名前付きの引数で渡す（MyBatis の @Param）
    int updateTrackingRecord(
            @Param("trackingNumber") String trackingNumber,
            @Param("expectedVersion") long expectedVersion,
            @Param("currentStatus") String currentStatus,
            @Param("statusBasisMilestoneNo") Integer statusBasisMilestoneNo,
            @Param("underReviewReason") String underReviewReason,
            @Param("latestEta") OffsetDateTime latestEta,
            @Param("latestEtaBasis") String latestEtaBasis,
            @Param("latestEtaBasisMilestoneNo") Integer latestEtaBasisMilestoneNo,
            @Param("lastAcquiredAt") OffsetDateTime lastAcquiredAt,
            @Param("nextExpectedAt") OffsetDateTime nextExpectedAt,
            @Param("voyageArrival") VoyageArrivalColumns voyageArrival,
            @Param("updatedAt") OffsetDateTime updatedAt);

    /** その航海が最後の区間（その追跡番号の最大の区間番号）の追跡番号を追跡番号の順に（DE-12。Bolt 39g4b。索引 ix_scheduled_leg_voyage）。 */
    List<String> findTrackingNumbersByFinalLegVoyage(@Param("voyageNumber") String voyageNumber);

    /**
     * 航海の到着予定と順の鍵の 4 列の値（UPDATE の引数をまとめる。Bolt 39g4b）。受けていなければ 4 つとも null。
     *
     * @param arrivalAt 航海の到着予定（結べなければ null）
     * @param publishedAt 公開した時刻
     * @param acquiredAt 取得時刻
     * @param sourceRef 出典の参照（受信記録 ID）
     */
    record VoyageArrivalColumns(
            OffsetDateTime arrivalAt, OffsetDateTime publishedAt, OffsetDateTime acquiredAt, String sourceRef) {}

    void insertMilestone(MilestoneRow row);

    /** 訂正の承認で決め直した状態を書く（採用と確認中の間だけ。値と採用の記録は書き換えない。Bolt 74）。どちらでもなければ 0 件。 */
    int updateMilestoneRestatement(MilestoneRow row);

    /** 承認待ちの訂正の判断（承認か却下。状態と判断の列）を書く（Bolt 74・74-1）。承認待ちでなければ 0 件。 */
    int updateCorrectionDecision(CorrectionRow row);

    /** 訂正を足す（Bolt 73。訂正は削除しない。T-INV-01）。 */
    void insertDraftRevision(DraftRevisionRow row);

    List<DraftRevisionRow> findDraftRevisions(@Param("trackingNumber") String trackingNumber);

    void insertCorrection(CorrectionRow row);

    /** 追跡記録の訂正（訂正番号の順。Bolt 73）。 */
    List<CorrectionRow> findCorrections(@Param("trackingNumber") String trackingNumber);

    /** 下書きを採用か確認中に書き換える（Bolt 39gb。確認中は Bolt 39gc）。下書きでなければ 0 件。 */
    int updateMilestoneAdoption(MilestoneRow row);

    /** 実績番号の実績の件数（0 か 1。Bolt 39gb の P-5）。 */
    int countMilestone(@Param("trackingNumber") String trackingNumber, @Param("milestoneNo") int milestoneNo);

    /** 主要実績を実績番号の順に（Bolt 26b）。 */
    List<MilestoneRow> findMilestones(@Param("trackingNumber") String trackingNumber);

    Optional<TrackingRecordRow> findTrackingRecordByBookingId(@Param("bookingId") UUID bookingId);

    Optional<TrackingRecordRow> findTrackingRecordByTrackingNumber(@Param("trackingNumber") String trackingNumber);

    /** 追跡番号の行を呼び手のトランザクションが終わるまで押さえる（Bolt 39g）。追跡記録がなければ null。 */
    String lockByTrackingNumber(@Param("trackingNumber") String trackingNumber);

    /** C-10 照会の結果（Bolt 27）。追跡番号と荷主企業で絞る。 */
    Optional<TrackingRecordRow> findTrackingRecordByTrackingNumberAndShipper(
            @Param("trackingNumber") String trackingNumber, @Param("shipperCompanyId") UUID shipperCompanyId);

    /** C-10 追跡の照会の一覧（Bolt 27）。荷主企業で絞り、追跡の開始時刻の新しい順（同じ時刻なら追跡番号の順）に上限まで。 */
    List<TrackingRecordSummaryRow> findRecentSummariesByShipper(
            @Param("shipperCompanyId") UUID shipperCompanyId, @Param("limit") int limit);

    /** S-11 追跡一覧（Bolt 26）。荷主企業の集合（担当企業。Bolt 38g）で絞り、追跡の開始時刻の新しい順（同じ時刻なら追跡番号の順）に上限まで。 */
    List<TrackingRecordSummaryRow> findRecentSummaries(
            @Param("shipperCompanyIds") Collection<UUID> shipperCompanyIds, @Param("limit") int limit);

    List<ScheduledLegRow> findScheduledLegs(@Param("trackingNumber") String trackingNumber);

    /** 予約状態を期待版で書き、版を 1 進める（Bolt 65）。更新した行の数（0 なら版の不一致）。 */
    int updateBookingStatus(
            @Param("trackingNumber") String trackingNumber,
            @Param("expectedVersion") long expectedVersion,
            @Param("bookingStatus") String bookingStatus,
            @Param("updatedAt") java.time.OffsetDateTime updatedAt);
}
