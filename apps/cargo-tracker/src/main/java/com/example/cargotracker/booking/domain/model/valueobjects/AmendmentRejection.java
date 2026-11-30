package com.example.cargotracker.booking.domain.model.valueobjects;

/** 変更・取消しの申請を受け付けない理由（US-05 AC3。Bolt 64）。 */
public enum AmendmentRejection {
    /** 画面を開いた後に、ほかの操作で予約が更新されている（B-INV-09。Bolt 67）。 */
    STALE_VERSION,
    /** 変更中の予約（Bolt 65-1）。 */
    UNDER_AMENDMENT,
    /** 取り消した予約（Bolt 65）。 */
    CANCELLED,
    /** 確定済みで集荷の前の予約でない（B-INV-06）。 */
    NOT_BEFORE_PICKUP,
    /** 承認待ちの申請がある（B-INV-13）。 */
    ALREADY_PENDING,
    DETAIL_REQUIRED,
    DETAIL_TOO_LONG
}
