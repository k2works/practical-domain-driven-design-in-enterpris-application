package com.example.cargotracker.tracking.domain.model.aggregates;

/**
 * 追跡の予定を新しい経路版に置き換えない理由（US-08 AC1。Bolt 84-3）。どれも再配信で直らないので、例外にせず終える。
 * ずれが残り人の対応が要る理由（{@link #requiresAttention()}）は、有人案件を起票して運用で気づけるようにする（W13 の H-3。Bolt 88）。
 */
public enum ScheduleReassignmentRefusal {
    /** 予約が取り消された追跡。 */
    BOOKING_CANCELLED(false),
    /** 完了した追跡（引渡し済み）。 */
    TRACKING_COMPLETED(false),
    /** 案件が違うか、現在の予定の経路版が差し替え前として伝えられた経路版と一致しない。 */
    PREVIOUS_VERSION_MISMATCH(true),
    /** 採用済みの出発の実績がある区間が、新しい経路版で変わっている（実行済みの区間は変えない）。 */
    EXECUTED_LEG_CHANGED(true);

    private final boolean requiresAttention;

    ScheduleReassignmentRefusal(boolean requiresAttention) {
        this.requiresAttention = requiresAttention;
    }

    /** 取消し・完了は正常（追跡を変えなくてよい）。経路版の不一致と実行済み区間の変更は、見積り・予約とのずれが残るので人の対応が要る。 */
    public boolean requiresAttention() {
        return requiresAttention;
    }
}
