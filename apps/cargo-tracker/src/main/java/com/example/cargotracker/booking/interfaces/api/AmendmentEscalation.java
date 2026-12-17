package com.example.cargotracker.booking.interfaces.api;

/**
 * 集荷の後の変更・取消しの申請の有人対応への引き継ぎ（予約の公開 API。ADR-025。Bolt 66）。<strong>追跡が実装し、予約が呼ぶ</strong>。
 * 依存の向き（追跡 → 予約）を変えずに、受付番号を同期で受ける。呼び手のトランザクションの中で呼ぶ。認可は予約（呼び手）が済ませる。
 * 追跡の実装は、認可を通らないシステムの起票を使う。
 */
public interface AmendmentEscalation {

    /**
     * 有人案件を起票する。同じ申請（追跡番号と申請番号）からは 2 件起票せず、起票済みの受付番号を返す。
     *
     * @param request 引き継ぐ申請
     * @return 受付番号
     */
    AmendmentEscalationReceipt escalate(AmendmentEscalationRequest request);
}
