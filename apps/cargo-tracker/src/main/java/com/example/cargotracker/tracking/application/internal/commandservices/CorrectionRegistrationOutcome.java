package com.example.cargotracker.tracking.application.internal.commandservices;

import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import java.util.Objects;

/** 主要実績の訂正の登録と確かめの結果（US-13 AC2・AC3。Bolt 73）。画面が結果ごとの文言を示す。 */
public sealed interface CorrectionRegistrationOutcome {

    /**
     * 登録した。訂正は承認待ち。
     *
     * @param correctionNo 訂正番号
     * @param milestoneNo 対象の実績番号
     */
    record Registered(int correctionNo, int milestoneNo) implements CorrectionRegistrationOutcome {}

    /** 確かめた結果、登録できる（何も書いていない）。 */
    record Acceptable() implements CorrectionRegistrationOutcome {}

    /**
     * 受け付けない。
     *
     * @param reason 理由
     */
    record Rejected(CorrectionRejectionReason reason) implements CorrectionRegistrationOutcome {

        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** 画面を開いた後に、ほかの更新が先にこの追跡記録を変更した。 */
    record Conflict() implements CorrectionRegistrationOutcome {}

    /** 追跡番号の追跡記録がない。 */
    record NotFound() implements CorrectionRegistrationOutcome {}

    /** 追跡記録の荷主企業が操作者の担当企業でない。何も書かず、版や実績を示さない。 */
    record OutOfScope() implements CorrectionRegistrationOutcome {}

    /** 操作者が追跡管理者でない。 */
    record NotPermitted() implements CorrectionRegistrationOutcome {}
}
