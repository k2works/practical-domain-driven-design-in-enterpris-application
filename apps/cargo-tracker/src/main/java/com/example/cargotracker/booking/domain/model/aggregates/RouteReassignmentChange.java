package com.example.cargotracker.booking.domain.model.aggregates;

import java.util.Objects;

/**
 * 予約への新しい経路版の割当ての結果（{@link Booking#reassignRoute}。US-08 AC1。Bolt 84-2）。割り当てた予約は呼び手が保存する。
 */
public sealed interface RouteReassignmentChange {

    /**
     * 新しい経路版を指す確定済みの予約版を足した。
     *
     * @param booking 予約版を足した予約（集約の版はリポジトリが保存のときに増やす）
     */
    record Changed(Booking booking) implements RouteReassignmentChange {

        public Changed {
            Objects.requireNonNull(booking, "booking");
        }
    }

    /** すでに同じ新しい経路版を指している（DE-34 の再配信。何もしない）。 */
    record Unchanged() implements RouteReassignmentChange {}

    /**
     * 割り当てない。
     *
     * @param reason 理由
     */
    record Refused(RouteReassignmentRefusal reason) implements RouteReassignmentChange {

        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
