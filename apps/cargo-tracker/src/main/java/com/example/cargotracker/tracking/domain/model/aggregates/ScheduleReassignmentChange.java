package com.example.cargotracker.tracking.domain.model.aggregates;

/** 追跡の予定の置き換えの結果（US-08 AC1、T-INV-08・T-INV-10。Bolt 84-3）。 */
public sealed interface ScheduleReassignmentChange {

    /**
     * 予定を新しい経路版にした。
     *
     * @param trackingRecord 予定・当初の到着予定・導出し直した値を持つ追跡記録（集約の版は変えない。保存のときに増やす）
     */
    record Changed(TrackingRecord trackingRecord) implements ScheduleReassignmentChange {}

    /** すでに同じ新しい経路版（再通知。何もしない）。 */
    record Unchanged() implements ScheduleReassignmentChange {}

    /**
     * 置き換えなかった。
     *
     * @param reason 理由
     */
    record Refused(ScheduleReassignmentRefusal reason) implements ScheduleReassignmentChange {}
}
