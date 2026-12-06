package com.example.cargotracker.identity.application.internal.commandservices;

import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import java.util.Objects;

/**
 * 参照許可の取消しの結果（US-19 AC4。W14 の Bolt 92）。取り消したときと、すでに閉じていたときだけ、許可の状態を持つ。
 */
public sealed interface ConsigneeRevocationOutcome {

    /** 取り消した（取消しの前の状態は {@code before}）。 */
    record Revoked(AccessGrant grant, AccessGrantStatus before) implements ConsigneeRevocationOutcome {
        public Revoked {
            Objects.requireNonNull(grant, "grant");
            Objects.requireNonNull(before, "before");
        }
    }

    /** すでに閉じている（取消し済み・期限切れ・有効期間を過ぎた招待）。重ねて取り消さなかった。 */
    record AlreadyClosed(AccessGrantStatus status) implements ConsigneeRevocationOutcome {
        public AlreadyClosed {
            Objects.requireNonNull(status, "status");
        }
    }

    /** 予約か許可がない。 */
    record NotFound() implements ConsigneeRevocationOutcome {}

    /** 別の企業の予約。試行の記録は呼び手が行う。 */
    record OutOfScopeBooking() implements ConsigneeRevocationOutcome {}

    /** 自社の予約の許可ではない許可の ID（ほかの予約・ほかの荷主の許可）。試行の記録は呼び手が行う。 */
    record OutOfScopeGrant() implements ConsigneeRevocationOutcome {}

    /** 荷主担当者の役割でない。 */
    record Forbidden() implements ConsigneeRevocationOutcome {}
}
