package com.example.cargotracker.tracking.application.internal.commandservices;

/** 追跡の予定を、予約が戻る経路版へ戻した結果（Bolt 101-3）。業務の理由で戻せないときも例外にしない。 */
public enum TrackingScheduleRestoreOutcome {
    /** 予定を戻した。 */
    RESTORED,
    /** すでに戻す先の経路版だった。 */
    UNCHANGED,
    /** 戻せなかった。有人案件を起票した（予約の取りやめは通す）。 */
    NOT_RESTORED,
    /** 追跡が始まっていない（予約が違う場合を含む）。 */
    TRACKING_NOT_STARTED
}
