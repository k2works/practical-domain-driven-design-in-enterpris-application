package com.example.cargotracker.tracking.domain.model.rules;

import com.example.cargotracker.shared.annotation.ddd.DomainRule;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.domain.model.entities.Correction;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackedBookingStatus;
import java.util.Collection;
import java.util.Optional;

/**
 * 訂正の登録の規則。主要実績の訂正を受け付けるかを判定する純粋な関数（US-13 AC2・AC3。Bolt 73）。判定の順は、取消済みの予約 → ない実績 →
 * 対象外の状態 → 同じ実績の承認待ち → 理由なし → 理由が長い → 値が同じ → 未来の発生時刻（対象の拒否を先に、入力の拒否を後にする）。
 */
@DomainRule
public class CorrectionRegistrationRule {

    private static final int REASON_MAX_LENGTH = 4000;

    /**
     * 訂正を受け付けない理由。
     *
     * @param bookingStatus 追跡記録の予約状態
     * @param target 対象の実績（なければ空）
     * @param corrections 追跡記録の訂正
     * @param value 訂正の値
     * @param reason 理由
     * @param registeredAt 登録時刻
     * @return 受け付けない理由（受け付けるなら空）
     */
    public Optional<CorrectionRejectionReason> rejection(
            TrackedBookingStatus bookingStatus,
            Optional<Milestone> target,
            Collection<Correction> corrections,
            CorrectedMilestoneValue value,
            String reason,
            UtcInstant registeredAt) {
        return targetRejection(bookingStatus, target, corrections)
                .or(() -> reasonRejection(reason))
                .or(() -> valueRejection(target.orElseThrow(), value, registeredAt));
    }

    /**
     * 入力を見る前に、対象の実績を訂正できない理由（画面が訂正の入口を出し分けるのにも使う）。
     *
     * @param bookingStatus 追跡記録の予約状態
     * @param target 対象の実績（なければ空）
     * @param corrections 追跡記録の訂正
     * @return 訂正できない理由（訂正できるなら空）
     */
    public Optional<CorrectionRejectionReason> targetRejection(
            TrackedBookingStatus bookingStatus, Optional<Milestone> target, Collection<Correction> corrections) {
        if (bookingStatus == TrackedBookingStatus.CANCELLED) {
            return Optional.of(CorrectionRejectionReason.BOOKING_CANCELLED);
        }
        if (target.isEmpty()) {
            return Optional.of(CorrectionRejectionReason.MILESTONE_NOT_FOUND);
        }
        Milestone milestone = target.get();
        if (milestone.state() != MilestoneState.ADOPTED && milestone.state() != MilestoneState.UNDER_REVIEW) {
            return Optional.of(CorrectionRejectionReason.NOT_CORRECTABLE_STATE);
        }
        boolean pending = corrections.stream()
                .anyMatch(correction -> correction.milestoneNo() == milestone.milestoneNo() && correction.isPending());
        return pending ? Optional.of(CorrectionRejectionReason.PENDING_EXISTS) : Optional.empty();
    }

    private static Optional<CorrectionRejectionReason> reasonRejection(String reason) {
        if (reason.isBlank()) {
            return Optional.of(CorrectionRejectionReason.REASON_REQUIRED);
        }
        return reason.length() > REASON_MAX_LENGTH
                ? Optional.of(CorrectionRejectionReason.REASON_TOO_LONG)
                : Optional.empty();
    }

    private static Optional<CorrectionRejectionReason> valueRejection(
            Milestone target, CorrectedMilestoneValue value, UtcInstant registeredAt) {
        if (target.kind() == value.kind()
                && target.location().equals(value.location())
                && target.occurredAt().instant().equals(value.occurredAt().instant())) {
            return Optional.of(CorrectionRejectionReason.UNCHANGED);
        }
        return value.occurredAt().instant().isAfter(registeredAt.instant())
                ? Optional.of(CorrectionRejectionReason.OCCURRED_IN_FUTURE)
                : Optional.empty();
    }
}
