package com.example.cargotracker.tracking.domain.model.rules;

import com.example.cargotracker.shared.annotation.ddd.DomainRule;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevisionRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackedBookingStatus;
import java.util.Optional;

/**
 * 下書きの修正の規則。下書き実績の修正を受け付けるかを判定する純粋な関数（US-13 AC4。Bolt 75。台帳 D-182。仮）。判定の順は、取消済みの予約 →
 * ない実績 → 候補でない → 値が同じ → 未来の発生時刻。
 */
@DomainRule
public class DraftRevisionRule {

    /**
     * 値を見る前に、実績を直せない理由（画面が修正の入口を出し分けるのにも使う）。
     *
     * @param bookingStatus 追跡記録の予約状態
     * @param target 対象の実績（なければ空）
     * @param candidate 対象が採用の候補の下書きか
     * @return 直せない理由（直せるなら空）
     */
    public Optional<DraftRevisionRefusal> targetRejection(
            TrackedBookingStatus bookingStatus, Optional<Milestone> target, boolean candidate) {
        if (bookingStatus == TrackedBookingStatus.CANCELLED) {
            return Optional.of(DraftRevisionRefusal.BOOKING_CANCELLED);
        }
        if (target.isEmpty()) {
            return Optional.of(DraftRevisionRefusal.MILESTONE_NOT_FOUND);
        }
        return candidate ? Optional.empty() : Optional.of(DraftRevisionRefusal.NOT_CANDIDATE);
    }

    /**
     * 直した後の値を受け付けない理由。比べる相手は今の効く値。
     *
     * @param target 対象の実績（効く値）
     * @param value 直した後の値
     * @param revisedAt 直す時刻
     * @return 受け付けない理由（受け付けるなら空）
     */
    public Optional<DraftRevisionRefusal> valueRejection(
            Milestone target, CorrectedMilestoneValue value, UtcInstant revisedAt) {
        if (target.kind() == value.kind()
                && target.location().equals(value.location())
                && target.occurredAt().instant().equals(value.occurredAt().instant())) {
            return Optional.of(DraftRevisionRefusal.UNCHANGED);
        }
        return value.occurredAt().instant().isAfter(revisedAt.instant())
                ? Optional.of(DraftRevisionRefusal.OCCURRED_IN_FUTURE)
                : Optional.empty();
    }
}
