package com.example.cargotracker.booking.interfaces.api;

import java.util.Optional;
import java.util.UUID;

/**
 * 経路設計の画面に出す、承認した変更の申請の内容と理由の照会（予約の公開 API。D-200。Bolt 122）。<strong>予約が実装し、経路設計が呼ぶ</strong>。
 * 読むだけで、呼び手のトランザクションの中でも外でも呼べる。
 */
public interface BookingAmendmentRequestQuery {

    /**
     * 輸送要求の予約が変更中で、経路に影響する変更として承認した申請があるとき、その内容と理由を返す。予約が合意している経路版の案件が、引数の案件と
     * 違うときは返さない（別の案件に荷主の申請を見せない）。
     *
     * @param transportRequestId 輸送要求 ID
     * @param routingCaseNumber 経路設計案件の番号の表記
     * @return 承認した申請。変更中でない・料金だけに影響する・案件が違う・予約がないなら空
     */
    Optional<BookingAmendmentRequestNote> findApprovedRouteChange(UUID transportRequestId, String routingCaseNumber);
}
