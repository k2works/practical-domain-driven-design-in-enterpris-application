package com.example.cargotracker.booking.interfaces.api;

/**
 * 経路の割当て直し（予約の公開 API の操作。US-08 AC1、B-INV-08。Bolt 84-2）。経路設計が再設計で新しい経路版を確定した（DE-34）ことを
 * 経路設計の listener が受けて呼び、見積りの予約に新しい経路版を指す確定済みの予約版を足させる。冪等で、同じ新しい経路版の再通知は
 * 何もしない。業務の理由で割り当てないときは例外にせず結果で返す。
 */
public interface RouteReassignment {

    /**
     * 見積りの予約に新しい経路版を割り当てる。
     *
     * @param request 新しい経路版（見積り ID・案件番号・差し替え前と新しい経路版番号・確定者と確定時刻）
     * @return 割当ての結果
     */
    RouteReassignmentReceipt reassign(RouteReassignmentRequest request);
}
