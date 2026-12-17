package com.example.cargotracker.booking.domain.model.aggregates;

import java.util.Objects;

/** 変更中の予約を確定済みに戻す操作の結果（{@link Booking#confirmAmendment}。US-05 AC4。Bolt 99-1）。確定した予約は呼び手が保存する。 */
public sealed interface AmendmentConfirmationResult {

    /**
     * 確定済みに戻した。
     *
     * @param booking 確定した版を足した予約（集約の版はリポジトリが保存のときに増やす）
     */
    record Confirmed(Booking booking) implements AmendmentConfirmationResult {

        public Confirmed {
            Objects.requireNonNull(booking, "booking");
        }
    }

    /**
     * 確定しない。
     *
     * @param reason 理由
     */
    record Refused(AmendmentConfirmationRefusal reason) implements AmendmentConfirmationResult {

        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
