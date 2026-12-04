package com.example.cargotracker.quotation.domain.model.valueobjects;

/**
 * 割り当てた経路版の差し替えの結果（US-08 AC1。Bolt 84-1）。差し替えたか、同じ経路版をすでに差し替えていたか（冪等）か、差し替えなかった理由。
 */
public enum RouteReplacementResult {
    /** 差し替えた（荷主承認待ち。承認済みだったときは承認を取り消して荷主承認待ちに戻る）。 */
    REPLACED,
    /** 同じ新しい経路版をすでに割り当てている（DE-34 の再配信。何もしない）。 */
    ALREADY_REPLACED,
    /** 割り当て済みの経路版が、差し替え前として伝えられた経路版と一致しない。 */
    PREVIOUS_VERSION_MISMATCH,
    /** 経路版を割り当てていない見積り（詳細設計依頼済みの前後）。 */
    NOT_REPLACEABLE,
    /** 見積りが置換済み・失効・無効（記録）。 */
    RETIRED,
    /** 輸送要求の予約が確定している（予約の経路版の更新は Bolt 84-2）。見積りの集約ではなく入力ポートが判定する。 */
    ALREADY_BOOKED
}
