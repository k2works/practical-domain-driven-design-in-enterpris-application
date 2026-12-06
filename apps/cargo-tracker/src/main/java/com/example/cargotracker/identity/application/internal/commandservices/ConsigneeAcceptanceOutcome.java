package com.example.cargotracker.identity.application.internal.commandservices;

import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import java.util.Objects;

/**
 * 招待の受諾の結果（US-19 AC2。W14 の Bolt 91）。受諾したときと、すでに受諾済みのとき以外は、許可の中身を持たない。
 */
public sealed interface ConsigneeAcceptanceOutcome {

    /** 受諾した（許可が有効になった）。 */
    record Accepted(AccessGrant grant) implements ConsigneeAcceptanceOutcome {
        public Accepted {
            Objects.requireNonNull(grant, "grant");
        }
    }

    /** すでに受諾済みで、重ねて受諾しなかった。 */
    record AlreadyAccepted(AccessGrant grant) implements ConsigneeAcceptanceOutcome {
        public AlreadyAccepted {
            Objects.requireNonNull(grant, "grant");
        }
    }

    /** 有効期間を過ぎていて、受諾できない（招待は期限切れにした）。 */
    record Expired() implements ConsigneeAcceptanceOutcome {}

    /** 取り消した・期限切れの招待で、受諾できない。 */
    record Closed(AccessGrantStatus status) implements ConsigneeAcceptanceOutcome {
        public Closed {
            Objects.requireNonNull(status, "status");
        }
    }

    /** 許可がない。 */
    record NotFound() implements ConsigneeAcceptanceOutcome {}

    /** 別の企業の許可。試行の記録は呼び手が行う。 */
    record OutOfScope() implements ConsigneeAcceptanceOutcome {}

    /** 荷受人の役割でない。 */
    record Forbidden() implements ConsigneeAcceptanceOutcome {}
}
