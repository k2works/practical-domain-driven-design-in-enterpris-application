package com.example.cargotracker.booking.interfaces.api;

/**
 * 変更の取りやめを追跡の予定へ反映する入口（予約の公開 API。ADR-024 と同じ向き。Bolt 101-3、台帳 D-198）。<strong>追跡が実装し、予約が
 * 呼ぶ</strong>。依存の向き（追跡 → 予約）を変えずに、取りやめのトランザクションの中で同期に呼ぶ。
 */
public interface TrackingScheduleRestoreGate {

    /**
     * 追跡の予定を、予約が戻る経路版へ戻す。戻せない業務の理由は例外にせず、追跡が有人案件にして運用へ知らせる（予約の取りやめは通す）。
     * 追跡が始まっていなければ何もしない。呼び手のトランザクションの中でだけ呼ぶ。
     *
     * @param request 戻す依頼
     */
    void restoreSchedule(ScheduleRestoreRequest request);
}
