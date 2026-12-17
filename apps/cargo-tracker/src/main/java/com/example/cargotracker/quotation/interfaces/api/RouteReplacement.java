package com.example.cargotracker.quotation.interfaces.api;

/**
 * 経路の差し替え（見積りの公開 API の操作。US-08 AC1。Bolt 84-1）。経路設計が再設計で新しい経路版を確定した（DE-34）ことを経路設計の
 * listener が受けて呼び、依頼元の見積りに割り当てた経路版を前の版から新しい版に差し替える。荷主の承認が済んでいた見積りは承認を取り消して
 * 荷主承認待ちに戻る。冪等で、同じ新しい経路版の差し替えは何もしない。業務の理由で差し替えないときは例外にせず結果で返す。
 * 初回の割当て（{@link RouteAssignment}）とは別の操作にする。
 */
public interface RouteReplacement {

    /**
     * 依頼元の見積りに割り当てた経路版を、新しい経路版に差し替える。
     *
     * @param request 差し替える新しい経路版（案件番号・経路版番号・差し替え前の経路版番号・確定の時刻・区間の写し）
     * @return 差し替えの結果
     */
    RouteReplacementReceipt reassign(RouteReplacementRequest request);
}
