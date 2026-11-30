package com.example.cargotracker.booking.domain.model.valueobjects;

/** 変更・取消しの申請の判断を受け付けない理由（US-05 AC5。Bolt 65）。 */
public enum AmendmentDecisionRejection {
    ALREADY_DECIDED,
    /** 画面を開いた後に、ほかの操作で予約が更新されている（B-INV-09。Bolt 67）。 */
    STALE_VERSION,
    /** 取消しでない申請を取消しとして承認しようとした。 */
    NOT_CANCELLATION,
    /** 変更でない申請を変更として承認しようとした。 */
    NOT_CHANGE,
    /** 確定済みで集荷の前の予約でない（B-INV-06）。 */
    NOT_BEFORE_PICKUP,
    /** 追跡に採用済みか確認中の実績がある（承認の時点の同期の確かめ。ADR-024）。 */
    CARGO_MOVED,
    /** 追跡の開始が終わっていない。 */
    TRACKING_NOT_STARTED,
    NOTE_REQUIRED,
    NOTE_TOO_LONG
}
