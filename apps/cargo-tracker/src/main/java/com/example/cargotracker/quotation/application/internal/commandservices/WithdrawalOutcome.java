package com.example.cargotracker.quotation.application.internal.commandservices;

import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.domain.model.valueobjects.WithdrawalRejection;
import java.util.Objects;

/**
 * 本予約前の取下げの結果（US-05 AC2。Bolt 63）。
 */
public sealed interface WithdrawalOutcome {

    /**
     * 取下げを受け付け、取下げ済みになった。
     *
     * @param number 業務番号
     */
    record Withdrawn(TransportRequestNumber number) implements WithdrawalOutcome {

        public Withdrawn {
            Objects.requireNonNull(number, "number");
        }
    }

    /**
     * 業務の規則で受け付けなかった（取り下げられない状態、古い版、理由）。
     *
     * @param reason 理由
     */
    record Rejected(WithdrawalRejection reason) implements WithdrawalOutcome {

        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** 荷主企業の輸送要求に、その業務番号がない。 */
    record NotFound() implements WithdrawalOutcome {}

    /** 読み込んだ後に、見積りのほかの更新が先に保存された。何も変えていない。 */
    record Conflict() implements WithdrawalOutcome {}
}
