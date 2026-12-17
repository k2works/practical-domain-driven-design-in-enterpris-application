package com.example.cargotracker.tracking.domain.model.rules;

import com.example.cargotracker.shared.annotation.ddd.DomainRule;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;

/**
 * 訂正の反映の後の状態の規則。訂正を反映した後の実績の状態を決め直す純粋な関数（Bolt 74 の CP-74-2、台帳 D-179。仮）。決め直すのは、訂正した実績と
 * 確認中の実績で、実績番号の順に時系列の規則で判定する。反しなければ採用、反すれば確認中。比べる相手は、決め直さない採用の実績と、先に採用に
 * 決まった実績。誤っているのが採用の側でも、確認中から出られる（確認中の実績の値は正しいので訂正できない）。
 */
@DomainRule
public class CorrectionStateRule {

    private final MilestoneSequenceRule sequence = new MilestoneSequenceRule();

    /**
     * 決め直した状態。
     *
     * @param effective 訂正を反映した効く値の列
     * @param targets 決め直す実績番号
     * @return 実績番号ごとの決め直した状態
     */
    public Map<Integer, MilestoneState> restate(List<Milestone> effective, SortedSet<Integer> targets) {
        List<Milestone> settled = new ArrayList<>(effective.stream()
                .filter(milestone -> !targets.contains(milestone.milestoneNo()))
                .toList());
        Map<Integer, MilestoneState> states = new LinkedHashMap<>();
        for (int milestoneNo : targets) {
            Milestone target = effective.get(milestoneNo - 1);
            MilestoneState state =
                    sequence.isOutOfSequence(target, settled) ? MilestoneState.UNDER_REVIEW : MilestoneState.ADOPTED;
            states.put(milestoneNo, state);
            settled.add(target.restated(state));
        }
        return states;
    }
}
