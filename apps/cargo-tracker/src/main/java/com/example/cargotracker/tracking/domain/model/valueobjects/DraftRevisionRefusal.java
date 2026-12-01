package com.example.cargotracker.tracking.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 下書きの修正の拒否の理由。下書き実績の修正を受け付けない理由（Bolt 75。台帳 D-182。仮）。
 */
@ValueObject
public enum DraftRevisionRefusal {
    /** 取消済みの予約の追跡。 */
    BOOKING_CANCELLED,
    /** その実績番号の実績がない。 */
    MILESTONE_NOT_FOUND,
    /** 採用の候補の下書きでない。 */
    NOT_CANDIDATE,
    /** 今の値と同じ。 */
    UNCHANGED,
    /** 発生時刻が直す時刻より後。 */
    OCCURRED_IN_FUTURE
}
