package com.example.cargotracker.tracking.application.internal.commandservices;

import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissalRefusal;
import java.util.Objects;

/** 主要実績の訂正の却下の結果（Bolt 74-1）。画面が結果ごとの文言を示す。 */
public sealed interface CorrectionDismissalOutcome {

    /**
     * 却下した。
     *
     * @param correctionNo 訂正番号
     * @param milestoneNo 対象の実績番号
     */
    record Dismissed(int correctionNo, int milestoneNo) implements CorrectionDismissalOutcome {}

    /**
     * 受け付けない。
     *
     * @param reason 理由
     */
    record Refused(CorrectionDismissalRefusal reason) implements CorrectionDismissalOutcome {

        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** 画面を開いた後に、ほかの更新が先にこの追跡記録を変更した。 */
    record Conflict() implements CorrectionDismissalOutcome {}

    /** 追跡番号の追跡記録がない。 */
    record NotFound() implements CorrectionDismissalOutcome {}

    /** 追跡記録の荷主企業が操作者の担当企業でない。何も書かない。 */
    record OutOfScope() implements CorrectionDismissalOutcome {}

    /** 操作者が追跡管理者でない。 */
    record NotPermitted() implements CorrectionDismissalOutcome {}
}
