package com.example.cargotracker.tracking.application.internal.commandservices;

import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionApprovalRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingStatus;
import java.util.Objects;

/** 主要実績の訂正の承認の結果（US-13 AC1・AC5。Bolt 74）。画面が結果ごとの文言を示す。 */
public sealed interface CorrectionApprovalOutcome {

    /**
     * 承認して反映した。
     *
     * @param correctionNo 訂正番号
     * @param milestoneNo 対象の実績番号
     * @param currentStatus 導出し直した現在状態
     */
    record Approved(int correctionNo, int milestoneNo, TrackingStatus currentStatus)
            implements CorrectionApprovalOutcome {

        public Approved {
            Objects.requireNonNull(currentStatus, "currentStatus");
        }
    }

    /**
     * 受け付けない。
     *
     * @param reason 理由
     */
    record Rejected(CorrectionApprovalRejectionReason reason) implements CorrectionApprovalOutcome {

        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** 画面を開いた後に、ほかの更新が先にこの追跡記録を変更した。 */
    record Conflict() implements CorrectionApprovalOutcome {}

    /** 追跡番号の追跡記録がない。 */
    record NotFound() implements CorrectionApprovalOutcome {}

    /** 追跡記録の荷主企業が操作者の担当企業でない。何も書かない。 */
    record OutOfScope() implements CorrectionApprovalOutcome {}

    /** 操作者が追跡管理者でない。 */
    record NotPermitted() implements CorrectionApprovalOutcome {}
}
