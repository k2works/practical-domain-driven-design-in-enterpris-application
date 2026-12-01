package com.example.cargotracker.tracking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import java.util.List;
import java.util.stream.Stream;

/**
 * 実績の記録。追跡記録の原実績と下書きの修正と訂正の組で、下書きの修正（Bolt 75）と反映した訂正（Bolt 74）の値を順に重ねた「効く値」の列を
 * 作る（ADR-026）。原実績の値は変えない（T-INV-01）。下書きの修正と訂正は、それぞれ番号が 1 からの連番で、ある実績を指す（表の一意制約と
 * 外部キーと同じ規則）。
 *
 * @param recorded 原実績の列（実績番号の順。値は登録したまま、状態は今の状態）
 * @param draftRevisions 下書きの修正の列（修正番号の順）
 * @param corrections 訂正の列（訂正番号の順）
 */
@ValueObject
public record MilestoneLog(List<Milestone> recorded, List<DraftRevision> draftRevisions, List<Correction> corrections) {

    public MilestoneLog {
        recorded = List.copyOf(recorded);
        draftRevisions = List.copyOf(draftRevisions);
        for (int i = 0; i < draftRevisions.size(); i++) {
            DraftRevision revision = draftRevisions.get(i);
            if (revision.revisionNo() != i + 1
                    || revision.milestoneNo() < 1
                    || revision.milestoneNo() > recorded.size()) {
                throw new IllegalArgumentException("下書きの修正は 1 からの連番で、ある実績を指します: 修正 " + revision.revisionNo());
            }
        }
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

    /** 原実績の列を差し替える（下書きの修正と訂正は残す）。 */
    public MilestoneLog withRecorded(List<Milestone> newRecorded) {
        return new MilestoneLog(newRecorded, draftRevisions, corrections);
    }

    /** 訂正の列を差し替える（原実績と下書きの修正は残す）。 */
    public MilestoneLog withCorrections(List<Correction> newCorrections) {
        return new MilestoneLog(recorded, draftRevisions, newCorrections);
    }

    /** 下書きの修正を足す（原実績と訂正は残す）。 */
    public MilestoneLog plusRevision(DraftRevision revision) {
        return new MilestoneLog(
                recorded,
                Stream.concat(draftRevisions.stream(), Stream.of(revision)).toList(),
                corrections);
    }

    /**
     * 効く値の列。実績ごとに、下書きの修正のうち修正番号が最も大きいものを重ね、その上に反映済みの訂正のうち訂正番号が最も大きいものを重ねる
     * （下書きの修正は採用の前、訂正は採用の後なので、この順になる）。
     */
    public List<Milestone> effective() {
        return recorded.stream().map(this::revised).map(this::overlaid).toList();
    }

    /** 訂正を重ねる前の値（原実績に下書きの修正を重ねたもの。訂正の直前に効いていた値の元になる）。 */
    public Milestone uncorrected(int milestoneNo) {
        return revised(recorded.get(milestoneNo - 1));
    }

    private Milestone revised(Milestone milestone) {
        return draftRevisions.stream()
                .filter(revision -> revision.milestoneNo() == milestone.milestoneNo())
                .reduce((earlier, later) -> later)
                .map(revision -> milestone.withValue(revision.value()))
                .orElse(milestone);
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
