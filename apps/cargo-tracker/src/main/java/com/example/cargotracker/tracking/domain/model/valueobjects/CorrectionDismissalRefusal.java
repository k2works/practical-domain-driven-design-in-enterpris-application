package com.example.cargotracker.tracking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 訂正の却下の拒否の理由。訂正の却下を受け付けない理由で、拒否は永続化しない（Bolt 74-1）。
 */
@ValueObject
public enum CorrectionDismissalRefusal {
    /** ない訂正番号。 */
    NOT_FOUND,
    /** 承認待ちでない。 */
    NOT_PENDING,
    /** 却下の理由がない。 */
    REASON_REQUIRED,
    /** 却下の理由が長すぎる。 */
    REASON_TOO_LONG
}
