package com.example.cargotracker.tracking.domain.model.aggregates;

/** 追跡の予定を新しい経路版に置き換えない理由（US-08 AC1。Bolt 84-3）。どれも再配信で直らないので、警告のログで終える。 */
public enum ScheduleReassignmentRefusal {
    /** 予約が取り消された追跡。 */
    BOOKING_CANCELLED,
    /** 完了した追跡（引渡し済み）。 */
    TRACKING_COMPLETED,
    /** 案件が違うか、現在の予定の経路版が差し替え前として伝えられた経路版と一致しない。 */
    PREVIOUS_VERSION_MISMATCH,
    /** 採用済みの出発の実績がある区間が、新しい経路版で変わっている（実行済みの区間は変えない）。 */
    EXECUTED_LEG_CHANGED
}
