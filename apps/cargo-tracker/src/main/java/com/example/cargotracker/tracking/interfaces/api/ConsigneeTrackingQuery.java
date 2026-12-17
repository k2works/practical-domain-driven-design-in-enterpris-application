package com.example.cargotracker.tracking.interfaces.api;

import java.util.Optional;
import java.util.UUID;

/**
 * 荷受人に見せる追跡の項目の照会（追跡の公開 API。US-19 AC2。W14 の Bolt 91）。<strong>追跡が実装し、アクセス・監査が呼ぶ</strong>。
 * 参照許可があるかは呼び手が確かめ、この照会は予約を指して 4 つの項目（到着予定・現在状態・主要実績・最終更新時刻）だけを返す。
 */
public interface ConsigneeTrackingQuery {

    /**
     * 予約の追跡の項目を引く。
     *
     * @param bookingId 予約 ID
     * @return 追跡の項目。予約の追跡がまだなければ空
     */
    Optional<ConsigneeTrackingDisclosure> findByBookingId(UUID bookingId);
}
