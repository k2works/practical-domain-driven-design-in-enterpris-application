package com.example.cargotracker.booking.domain.model.aggregates;

import java.util.Objects;

/**
 * 予約への、料金の再見積りで荷主が再承認した見積りの割当ての結果（{@link Booking#assignReapprovedQuotation}。US-05 AC4。Bolt 100-2）。
 * 割り当てた予約は呼び手が保存する。
 */
public sealed interface QuotationReassignmentChange {

    /**
     * 新しい見積りを指す、確定していない予約版を足した。
     *
     * @param booking 予約版を足した予約（集約の版はリポジトリが保存のときに増やす）
     */
    record Changed(Booking booking) implements QuotationReassignmentChange {

        public Changed {
            Objects.requireNonNull(booking, "booking");
        }
    }

    /** すでに同じ見積りを指している、または現在の合意の見積りそのもの（DE-04 の再配信。何もしない）。 */
    record Unchanged() implements QuotationReassignmentChange {}

    /**
     * 割り当てない。
     *
     * @param reason 理由
     */
    record Refused(QuotationReassignmentRefusal reason) implements QuotationReassignmentChange {

        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
