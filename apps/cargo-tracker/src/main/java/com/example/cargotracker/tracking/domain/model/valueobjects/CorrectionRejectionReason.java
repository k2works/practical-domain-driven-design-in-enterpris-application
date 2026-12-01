package com.example.cargotracker.tracking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 訂正の拒否の理由。訂正の登録を受け付けない理由で、拒否は永続化しない（US-13 AC2。Bolt 73）。
 */
@ValueObject
public enum CorrectionRejectionReason {
    /** 取消済みの予約（T-INV-04）。 */
    BOOKING_CANCELLED,
    /** ない実績番号。 */
    MILESTONE_NOT_FOUND,
    /** 採用でも確認中でもない実績（下書きは直接の修正、保持のみは対象外）。 */
    NOT_CORRECTABLE_STATE,
    /** 同じ実績に承認待ちの訂正がある。 */
    PENDING_EXISTS,
    /** 理由がない（T-INV-06）。 */
    REASON_REQUIRED,
    /** 理由が長すぎる。 */
    REASON_TOO_LONG,
    /** 種類・場所・発生時刻がどれも今の値と同じ。 */
    UNCHANGED,
    /** 訂正の発生時刻が登録の時刻より後（T-INV-13 と同じ）。 */
    OCCURRED_IN_FUTURE
}
