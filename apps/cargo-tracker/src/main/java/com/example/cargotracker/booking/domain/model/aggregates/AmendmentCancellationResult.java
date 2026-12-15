package com.example.cargotracker.booking.domain.model.aggregates;

import java.util.Objects;

/** 変更中の予約を変更前の合意のまま確定済みに戻す操作の結果（{@link Booking#cancelAmendment}。US-05 AC4。Bolt 101-1）。取りやめた予約は呼び手が保存する。 */
public sealed interface AmendmentCancellationResult {

    /**
     * 取りやめて確定済みに戻した。
     *
     * @param booking 取りやめを確定した版を足した予約（集約の版はリポジトリが保存のときに増やす）
     */
    record Cancelled(Booking booking) implements AmendmentCancellationResult {

        public Cancelled {
            Objects.requireNonNull(booking, "booking");
        }
    }

    /**
     * 取りやめない。
     *
     * @param reason 理由
     */
    record Refused(AmendmentCancellationRefusal reason) implements AmendmentCancellationResult {

        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
