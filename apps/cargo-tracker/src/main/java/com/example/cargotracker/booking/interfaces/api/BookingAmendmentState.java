package com.example.cargotracker.booking.interfaces.api;

/**
 * 予約の変更中かどうか（予約の公開 API の照会の結果。D-199 の H-3b。Bolt 107-3）。予約の中身（料金・契約条件など）は渡さない。
 *
 * @param amending 変更中か
 * @param agreedRouteVersionNo 現在の合意の経路版番号
 * @param routeAffected 変更中で、承認した変更が経路に影響するか（真なら、予約は再設計で確定した新しい経路版を保留の版として受ける。偽なら受けない。
 *     D-204。Bolt 118-1）
 */
public record BookingAmendmentState(boolean amending, int agreedRouteVersionNo, boolean routeAffected) {}
