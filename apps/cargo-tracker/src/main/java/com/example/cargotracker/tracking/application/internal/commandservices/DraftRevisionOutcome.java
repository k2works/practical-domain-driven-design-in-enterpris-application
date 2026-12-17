package com.example.cargotracker.tracking.application.internal.commandservices;

import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevisionRefusal;
import java.util.Objects;

/** 下書き実績の修正の結果（Bolt 75）。画面が結果ごとの文言を示す。 */
public sealed interface DraftRevisionOutcome {

    /**
     * 直した。
     *
     * @param milestoneNo 直した実績番号
     */
    record Revised(int milestoneNo) implements DraftRevisionOutcome {}

    /**
     * 受け付けない。
     *
     * @param reason 理由
     */
    record Refused(DraftRevisionRefusal reason) implements DraftRevisionOutcome {

        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** 画面を開いた後に、ほかの更新が先にこの追跡記録を変更した。 */
    record Conflict() implements DraftRevisionOutcome {}

    /** 追跡番号の追跡記録がない。 */
    record NotFound() implements DraftRevisionOutcome {}

    /** 追跡記録の荷主企業が操作者の担当企業でない。何も書かない。 */
    record OutOfScope() implements DraftRevisionOutcome {}

    /** 操作者が追跡管理者でない。 */
    record NotPermitted() implements DraftRevisionOutcome {}
}
