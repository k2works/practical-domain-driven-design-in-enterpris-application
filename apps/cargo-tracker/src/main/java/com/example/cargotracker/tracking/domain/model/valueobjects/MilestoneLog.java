package com.example.cargotracker.tracking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import java.util.List;

/**
 * 実績の記録。追跡記録の原実績と訂正の組で、反映した訂正の値を重ねた「効く値」の列を作る（ADR-026。Bolt 74）。原実績の値は変えない
 * （T-INV-01）。訂正は訂正番号が 1 からの連番で、ある実績を指す（表の uk_correction_no と fk_correction_milestone と同じ規則）。
 *
 * @param recorded 原実績の列（実績番号の順。値は登録したまま、状態は今の状態）
 * @param corrections 訂正の列（訂正番号の順）
 */
@ValueObject
public record MilestoneLog(List<Milestone> recorded, List<Correction> corrections) {

    public MilestoneLog {
        recorded = List.copyOf(recorded);
        corrections = List.copyOf(corrections);
        for (int i = 0; i < corrections.size(); i++) {
            Correction correction = corrections.get(i);
            if (correction.correctionNo() != i + 1
                    || correction.milestoneNo() < 1
                    || correction.milestoneNo() > recorded.size()) {
                throw new IllegalArgumentException("訂正は 1 からの連番で、ある実績を指します: 訂正 " + correction.correctionNo());
            }
        }
    }

    /** 効く値の列。実績ごとに、反映済みの訂正のうち訂正番号が最も大きいものの種類・場所・発生時刻を重ねる。 */
    public List<Milestone> effective() {
        return recorded.stream().map(this::overlaid).toList();
    }

    private Milestone overlaid(Milestone milestone) {
        return corrections.stream()
                .filter(correction -> correction.milestoneNo() == milestone.milestoneNo()
                        && correction.status() == CorrectionStatus.APPLIED)
                .reduce((earlier, later) -> later)
                .map(correction -> milestone.withValue(correction.value()))
                .orElse(milestone);
    }
}
