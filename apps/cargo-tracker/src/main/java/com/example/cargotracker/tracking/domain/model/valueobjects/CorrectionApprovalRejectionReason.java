package com.example.cargotracker.tracking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 訂正の承認の拒否の理由。訂正の承認を受け付けない理由で、拒否は永続化しない（US-13 AC5。Bolt 74）。
 */
@ValueObject
public enum CorrectionApprovalRejectionReason {
    /** ない訂正番号。 */
    NOT_FOUND,
    /** 承認待ちでない。 */
    NOT_PENDING,
    /** 登録者本人の承認（T-INV-06）。 */
    SELF_APPROVAL,
    /** 取消済みの予約（T-INV-04）。 */
    BOOKING_CANCELLED,
    /** 完了した追跡（この版では承認しない。完了後の訂正は US-13 AC6）。 */
    TRACKING_COMPLETED,
    /** 反映すると採用の集荷がなくなる（進んだ予約を戻せない）。 */
    REMOVES_PICKUP,
    /** 反映すると採用の引渡しがなくなる（進んだ予約を戻せない）。 */
    REMOVES_DELIVERY
}
