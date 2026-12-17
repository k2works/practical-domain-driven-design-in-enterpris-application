package com.example.cargotracker.booking.interfaces.api;

import java.util.Optional;

/**
 * 予約の当事者の照会（予約の公開 API。US-19。W14 の Bolt 90）。<strong>予約が実装し、アクセス・監査が呼ぶ</strong>。荷受人の招待が、
 * 予約の荷受人と荷主企業を確かめるために使う。呼び手のトランザクションの中でも外でも呼べる（読むだけ）。
 */
public interface BookingPartyQuery {

    /**
     * 追跡番号から、予約の当事者を引く。
     *
     * @param trackingNumber 追跡番号の表記
     * @return 予約の当事者。追跡番号の形が誤り・予約がない・荷受人が分からない予約なら空
     */
    Optional<BookingParties> findByTrackingNumber(String trackingNumber);
}
