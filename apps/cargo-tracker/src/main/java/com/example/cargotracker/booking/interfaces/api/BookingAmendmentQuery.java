package com.example.cargotracker.booking.interfaces.api;

import java.util.Optional;

/**
 * 予約の変更中かどうかの照会（予約の公開 API。D-199 の H-3b。Bolt 107-3）。<strong>予約が実装し、追跡が呼ぶ</strong>。追跡が、予約の変更の承認が
 * 起こした再設計の確定を、変更中の予約のときだけ受けるために使う。呼び手のトランザクションの中でも外でも呼べる（読むだけ）。
 */
public interface BookingAmendmentQuery {

    /**
     * 追跡番号から、予約の変更中かどうかと現在の合意の経路版番号を引く。
     *
     * @param trackingNumber 追跡番号の表記
     * @return 予約の状態。追跡番号の形が誤り・予約がないなら空
     */
    Optional<BookingAmendmentState> findByTrackingNumber(String trackingNumber);
}
