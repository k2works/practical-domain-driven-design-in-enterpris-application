package com.example.cargotracker.booking.domain.model.valueobjects;

import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;

/**
 * 予約の要約（S-10 予約一覧と C-06 の荷主の予約一覧の読み取りモデル。Bolt 25b。C-06 は Bolt 27b）。集約を組み立てずに、一覧に要る値だけを予約の表から引く。前例
 * （{@code RoutingCaseSummary} など）と同じく、ドメイン層の一覧の読み取りモデルで、自分の集約の表だけを結ぶ。予約サガの状態は
 * 持たない（照会のサービスが予約サガのリポジトリからまとめて引く）。
 *
 * @param bookingId 予約 ID
 * @param trackingNumber 追跡番号
 * @param transportRequestNumber 業務番号の表記
 * @param quotationNo 見積り番号
 * @param committedAt 確定時刻（予約版 1 の commit 時刻。最初の確定の時刻）
 * @param amendmentPending 承認待ちの変更・取消しの申請があるか
 * @param cancelled 予約が取消済みか（C-06 の追跡の状況。Bolt 66-1）
 * @param status 予約の状態（S-10 の予約の状態の列と並び。D-202。Bolt 119）
 */
public record BookingSummary(
        BookingId bookingId,
        TrackingNumber trackingNumber,
        String transportRequestNumber,
        int quotationNo,
        UtcInstant committedAt,
        boolean amendmentPending,
        boolean cancelled,
        BookingStatus status) {

    /** 状態が確定済みの予約の要約。 */
    public BookingSummary(
            BookingId bookingId,
            TrackingNumber trackingNumber,
            String transportRequestNumber,
            int quotationNo,
            UtcInstant committedAt,
            boolean amendmentPending,
            boolean cancelled) {
        this(
                bookingId,
                trackingNumber,
                transportRequestNumber,
                quotationNo,
                committedAt,
                amendmentPending,
                cancelled,
                BookingStatus.CONFIRMED);
    }

    /** 取り消していない予約の要約。 */
    public BookingSummary(
            BookingId bookingId,
            TrackingNumber trackingNumber,
            String transportRequestNumber,
            int quotationNo,
            UtcInstant committedAt,
            boolean amendmentPending) {
        this(bookingId, trackingNumber, transportRequestNumber, quotationNo, committedAt, amendmentPending, false);
    }

    /** 承認待ちの変更・取消しの申請がない要約。 */
    public BookingSummary(
            BookingId bookingId,
            TrackingNumber trackingNumber,
            String transportRequestNumber,
            int quotationNo,
            UtcInstant committedAt) {
        this(bookingId, trackingNumber, transportRequestNumber, quotationNo, committedAt, false);
    }

    public BookingSummary {
        Objects.requireNonNull(bookingId, "bookingId");
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(transportRequestNumber, "transportRequestNumber");
        Objects.requireNonNull(committedAt, "committedAt");
        Objects.requireNonNull(status, "status");
    }

    /** 予約が変更中か（S-10 の並びで、承認待ちの申請がある予約と同じく先に出す）。 */
    public boolean amending() {
        return status == BookingStatus.AMENDING;
    }
}
