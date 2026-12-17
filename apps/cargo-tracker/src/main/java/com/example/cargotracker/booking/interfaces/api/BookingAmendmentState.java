package com.example.cargotracker.booking.interfaces.api;

/**
 * 予約の変更中かどうか（予約の公開 API の照会の結果。D-199 の H-3b。Bolt 107-3）。予約の中身（料金・契約条件など）は渡さない。
 *
 * @param amending 変更中か
 * @param agreedRouteVersionNo 現在の合意の経路版番号
 */
public record BookingAmendmentState(boolean amending, int agreedRouteVersionNo) {}
