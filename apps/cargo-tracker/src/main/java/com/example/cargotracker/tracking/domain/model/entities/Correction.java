package com.example.cargotracker.tracking.domain.model.entities;

import com.example.cargotracker.shared.annotation.ddd.Entity;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionDismissal;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
import java.util.Objects;

/**
 * 訂正。原実績を残したまま、理由を付けて新しい値を記録したもの（T-INV-01・06、BR-05。Bolt 73）。追跡記録の中で訂正番号で識別し、
 * 対象の実績を実績番号で指す。
 *
 * @param correctionNo 訂正番号（追跡記録の中で 1 から）
 * @param milestoneNo 対象の実績番号
 * @param value 訂正の値
 * @param reason 理由
 * @param status 状態
 * @param registeredBy 登録者
 * @param registeredAt 登録時刻
 * @param approvedBy 承認者（承認していなければ {@code null}）
 * @param approvedAt 承認時刻（承認者と同じときだけ持つ）
 * @param dismissal 却下の記録（却下の訂正だけが持つ。ほかは {@code null}。Bolt 74-1）
 */
@Entity
@SuppressWarnings("java:S107") // 訂正の属性をそのまま持つ（保存の形と同じ）
public record Correction(
        int correctionNo,
        int milestoneNo,
        CorrectedMilestoneValue value,
        String reason,
        CorrectionStatus status,
        UserId registeredBy,
        UtcInstant registeredAt,
        UserId approvedBy,
        UtcInstant approvedAt,
        CorrectionDismissal dismissal) {

    /** 却下していない訂正を作る。 */
    @SuppressWarnings("java:S107") // 訂正の属性をそのまま受け取る
    public Correction(
            int correctionNo,
            int milestoneNo,
            CorrectedMilestoneValue value,
            String reason,
            CorrectionStatus status,
            UserId registeredBy,
            UtcInstant registeredAt,
            UserId approvedBy,
            UtcInstant approvedAt) {
        this(
                correctionNo,
                milestoneNo,
                value,
                reason,
                status,
                registeredBy,
                registeredAt,
                approvedBy,
                approvedAt,
                null);
    }

    public Correction {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(registeredBy, "registeredBy");
        Objects.requireNonNull(registeredAt, "registeredAt");
        // 表の CHECK（ck_correction_approval・ck_correction_approver）と同じ規則
        if ((approvedBy == null) != (approvedAt == null)) {
            throw new IllegalArgumentException("承認者と承認の時刻はそろって持ちます: 訂正 " + correctionNo);
        }
        // 表の CHECK（ck_correction_decision）の却下の分と同じ規則（Bolt 74-1）
        if ((status == CorrectionStatus.REJECTED) != (dismissal != null)
                || (status == CorrectionStatus.REJECTED && approvedBy != null)) {
            throw new IllegalArgumentException("却下の訂正だけが却下の記録を持ち、承認の記録は持ちません: 訂正 " + correctionNo);
        }
        if (registeredBy.equals(approvedBy)) {
            throw new IllegalArgumentException("登録者は自分の訂正を承認できません: 訂正 " + correctionNo);
        }
    }

    /** 承認待ちの訂正を作る。 */
    public static Correction pending(
            int correctionNo,
            int milestoneNo,
            CorrectedMilestoneValue value,
            String reason,
            UserId registeredBy,
            UtcInstant registeredAt) {
        return new Correction(
                correctionNo,
                milestoneNo,
                value,
                reason,
                CorrectionStatus.PENDING_APPROVAL,
                registeredBy,
                registeredAt,
                null,
                null);
    }

    /** 承認して反映済みにした訂正（登録者本人は承認できない。T-INV-06。Bolt 74）。 */
    public Correction applied(UserId approver, UtcInstant at) {
        return new Correction(
                correctionNo,
                milestoneNo,
                value,
                reason,
                CorrectionStatus.APPLIED,
                registeredBy,
                registeredAt,
                Objects.requireNonNull(approver, "approver"),
                Objects.requireNonNull(at, "at"));
    }

    /** 却下した訂正（登録した本人も却下できる。台帳 D-181。仮。Bolt 74-1）。 */
    public Correction dismissed(CorrectionDismissal decision) {
        return new Correction(
                correctionNo,
                milestoneNo,
                value,
                reason,
                CorrectionStatus.REJECTED,
                registeredBy,
                registeredAt,
                null,
                null,
                Objects.requireNonNull(decision, "decision"));
    }

    /** 承認待ちか。 */
    public boolean isPending() {
        return status == CorrectionStatus.PENDING_APPROVAL;
    }
}
