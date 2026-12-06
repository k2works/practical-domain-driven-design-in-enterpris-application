package com.example.cargotracker.identity.application.internal.commandservices;

import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import java.util.Objects;

/**
 * 荷受人の招待の結果（US-19。W14 の Bolt 90）。招待を発行したときと、すでにあるとき以外は、予約の情報を何も持たない（AC3）。
 */
public sealed interface ConsigneeInvitationOutcome {

    /**
     * 招待を発行した（AC1）。
     *
     * @param grant 発行した許可
     * @param mailFailures 招待メールを送れなかった宛先の数（発行は残る。W14 の Bolt 91）
     */
    record Invited(AccessGrant grant, int mailFailures) implements ConsigneeInvitationOutcome {
        public Invited {
            Objects.requireNonNull(grant, "grant");
        }
    }

    /** 同じ予約・荷受人への招待か許可がすでにあり、発行しなかった（AC5）。既存の状態を持つ。 */
    record AlreadyInvited(AccessGrant existing) implements ConsigneeInvitationOutcome {
        public AlreadyInvited {
            Objects.requireNonNull(existing, "existing");
        }
    }

    /** 追跡番号の予約がない。 */
    record NotFound() implements ConsigneeInvitationOutcome {}

    /** 他社の予約（BR-07）。試行の記録は呼び手が行う。 */
    record OutOfScope() implements ConsigneeInvitationOutcome {}

    /** 招待できる役割（荷主担当者）でない。 */
    record Forbidden() implements ConsigneeInvitationOutcome {}

    /** 指定先が予約の荷受人と一致しない（AC3）。招待は発行しない。 */
    record NotConsignee() implements ConsigneeInvitationOutcome {}

    /** 荷受人企業に、登録済みの利用者がいない（AC6）。招待は発行しない。 */
    record NoRegisteredUser() implements ConsigneeInvitationOutcome {}
}
