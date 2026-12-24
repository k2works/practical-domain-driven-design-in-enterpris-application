package com.example.cargotracker.booking.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 貨物予約・予約版・予約サガ・処理済みコマンドの表の MyBatis マッパー。SQL は同じパッケージの BookingMapper.xml に置き、H2 と PostgreSQL の
 * 共通の構文で書く（ADR-007）。
 */
@Mapper
public interface BookingMapper {

    void insertBooking(BookingRow row);

    void insertBookingVersion(BookingVersionRow row);

    void insertBookingSaga(BookingSagaRow row);

    /** 予約サガの状態を期待版で更新し、版を 1 進める（Bolt 25）。更新した行の数（0 なら楽観ロックの競合）。 */
    int updateBookingSaga(
            @Param("id") UUID id,
            @Param("status") String status,
            @Param("currentStep") String currentStep,
            @Param("updatedAt") OffsetDateTime updatedAt,
            @Param("expectedVersion") long expectedVersion);

    void insertProcessedCommand(ProcessedCommandRow row);

    Optional<BookingRow> findBookingByTrackingNumber(@Param("trackingNumber") String trackingNumber);

    /** 予約 ID の行を押さえる（{@code SELECT … FOR UPDATE}。待ちは 10 秒で打ち切る。Bolt 39g2）。行がなければ null。 */
    UUID lockBookingById(@Param("id") UUID id);

    Optional<BookingRow> findBookingById(@Param("id") UUID id);

    /** 見積り ID の予約の行を押さえて予約 ID を返す。なければ null（Bolt 84-2）。 */
    UUID lockBookingByQuotationId(@Param("quotationId") UUID quotationId);

    /** 輸送要求 ID の予約の行を押さえて予約 ID を返す。なければ null（Bolt 100-2）。 */
    UUID lockBookingByTransportRequestId(@Param("transportRequestId") UUID transportRequestId);

    /** 輸送要求 ID の予約 ID を、行を押さえずに返す。なければ null（D-200。Bolt 122）。 */
    UUID findBookingIdByTransportRequestId(@Param("transportRequestId") UUID transportRequestId);

    /**
     * 予約の状態と輸送段階を期待版で更新し、版を 1 進める（Bolt 39g2）。予約版の番号は書かない（B-INV-08）。更新した行の数（0 なら版の不一致）。
     */
    int updateBookingTransportPhase(
            @Param("id") UUID id,
            @Param("status") String status,
            @Param("transportPhase") String transportPhase,
            @Param("updatedAt") OffsetDateTime updatedAt,
            @Param("updatedBy") UUID updatedBy,
            @Param("expectedVersion") long expectedVersion);

    List<BookingVersionRow> findVersions(@Param("bookingId") UUID bookingId);

    void insertAmendmentRequest(AmendmentRequestRow row);

    /** 承認待ちの申請を有人対応へ引き継ぐ（Bolt 66）。更新した行の数（0 なら承認待ちでない）。 */
    int handOverAmendmentRequest(
            @Param("bookingId") UUID bookingId,
            @Param("requestNo") int requestNo,
            @Param("handedOverAt") OffsetDateTime handedOverAt,
            @Param("caseNumber") String caseNumber);

    /** 承認待ちの申請に判断を書く（Bolt 65）。更新した行の数（0 なら承認待ちでない）。 */
    int decideAmendmentRequest(AmendmentDecisionRow decision);

    /** 申請の判断を書く値。 */
    record AmendmentDecisionRow(
            UUID bookingId,
            int requestNo,
            String status,
            UUID decidedBy,
            OffsetDateTime decidedAt,
            String decisionNote,
            Boolean priceAffected,
            Boolean routeAffected) {}

    /** 現在の予約版の番号を書く（Bolt 65-1）。行は {@code updateBookingTransportPhase} が期待版で押さえた後に更新する。 */
    void updateCurrentVersionNo(@Param("id") UUID id, @Param("currentVersionNo") int currentVersionNo);

    /** 予約の変更・取消申請を申請番号の順に引く（Bolt 64）。 */
    List<AmendmentRequestRow> findAmendmentRequests(@Param("bookingId") UUID bookingId);

    boolean existsByTrackingNumber(@Param("trackingNumber") String trackingNumber);

    Optional<String> findTrackingNumber(
            @Param("transportRequestNumber") String transportRequestNumber, @Param("quotationNo") int quotationNo);

    Optional<ProcessedCommandRow> findProcessedCommand(@Param("commandId") UUID commandId);

    Optional<BookingSagaRow> findSagaByBookingId(@Param("bookingId") UUID bookingId);

    /**
     * 荷主企業の集合（空でない）の予約の要約を確定時刻（予約版 1）の新しい順、同じ時刻なら追跡番号の順に上限まで引く（S-10。Bolt 25b・
     * 38f2）。
     */
    List<BookingSummaryRow> findRecentSummaries(
            @Param("shipperCompanyIds") Collection<UUID> shipperCompanyIds, @Param("limit") int limit);

    /** 荷主企業の予約の要約を S-10 と同じ並びで上限まで引く（C-06。他社の予約は引かない。BR-07。Bolt 27b）。索引 ix_booking_shipper_status。 */
    List<BookingSummaryRow> findRecentSummariesByShipper(
            @Param("shipperCompanyId") UUID shipperCompanyId, @Param("limit") int limit);

    /** 予約 ID の集合の予約サガの状態を 1 回で引く（S-10。Bolt 25b）。 */
    List<BookingSagaStatusRow> findSagaStatusesByBookingIds(@Param("bookingIds") Collection<UUID> bookingIds);
}
