package com.example.cargotracker.quotation.domain.model.valueobjects;

/**
 * 取下げを受け付けなかった理由（US-05 AC2。Bolt 63）。
 */
public enum WithdrawalRejection {
    /** 予約確定済みか、辞退・取下げで終わっているため取り下げられない。 */
    NOT_WITHDRAWABLE,
    /** 見ていた版が現在の版でない（ほかの人が先に条件を変更した。内容を確かめてから取り下げる）。 */
    STALE_VERSION,
    /** 理由がない（空・空白だけ）。 */
    REASON_REQUIRED,
    /** 理由が 4,000 文字を超える。 */
    REASON_TOO_LONG
}
