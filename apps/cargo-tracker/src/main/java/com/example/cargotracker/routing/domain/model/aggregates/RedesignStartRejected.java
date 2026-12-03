package com.example.cargotracker.routing.domain.model.aggregates;

import com.example.cargotracker.routing.domain.model.valueobjects.RedesignStartRejectionReason;
import java.util.Objects;

/** 再設計の開始を拒否した（US-08 AC3。Bolt 83）。理由を値で持ち、画面が理由ごとの文言を示す。 */
public final class RedesignStartRejected extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final RedesignStartRejectionReason reason;

    public RedesignStartRejected(RedesignStartRejectionReason reason, String message) {
        super(message);
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    public RedesignStartRejectionReason reason() {
        return reason;
    }
}
