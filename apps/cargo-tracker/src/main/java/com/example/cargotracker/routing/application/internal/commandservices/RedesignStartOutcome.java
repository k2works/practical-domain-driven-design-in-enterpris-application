package com.example.cargotracker.routing.application.internal.commandservices;

import com.example.cargotracker.routing.domain.model.valueobjects.RedesignStartRejectionReason;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import java.util.Objects;

/** 再設計の開始の結果（US-08 AC3。Bolt 83）。 */
public sealed interface RedesignStartOutcome {

    /**
     * 再設計を始めた（新しい作成中の経路版ができた）。
     *
     * @param number 案件番号
     * @param routeVersionNo 新しい経路版番号
     * @param previousRouteVersionNo 前の経路版番号
     */
    record Started(RoutingCaseNumber number, int routeVersionNo, int previousRouteVersionNo)
            implements RedesignStartOutcome {
        public Started {
            Objects.requireNonNull(number, "number");
        }
    }

    /**
     * 開始を拒否した。
     *
     * @param reason 理由
     */
    record Rejected(RedesignStartRejectionReason reason) implements RedesignStartOutcome {
        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** 案件番号の案件がない。 */
    record NotFound() implements RedesignStartOutcome {}

    /** 案件の荷主企業が操作者の担当企業でない（US-16 AC4）。何も書かずに返す。 */
    record OutOfScope() implements RedesignStartOutcome {}

    /** 画面を開いた後に、ほかの経路設計者が先に案件を更新した（版の不一致・楽観ロックの競合）。 */
    record Conflict() implements RedesignStartOutcome {}
}
