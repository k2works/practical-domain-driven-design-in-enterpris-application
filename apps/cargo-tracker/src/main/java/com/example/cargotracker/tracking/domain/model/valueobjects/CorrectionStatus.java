package com.example.cargotracker.tracking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 訂正の状態。承認待ちの訂正は、原実績も現在状態も変えない（T-INV-06。Bolt 73）。反映と却下は承認の操作で決まる。
 */
@ValueObject
public enum CorrectionStatus {
    /** 承認待ち。 */
    PENDING_APPROVAL,
    /** 反映済み。 */
    APPLIED,
    /** 却下。 */
    REJECTED
}
