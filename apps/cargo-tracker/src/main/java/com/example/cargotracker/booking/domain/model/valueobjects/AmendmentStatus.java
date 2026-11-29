package com.example.cargotracker.booking.domain.model.valueobjects;

/** 変更・取消申請の状態。申請の間も予約の状態は変えず、申請がこの状態を持つ（B-INV-06。Bolt 64）。 */
public enum AmendmentStatus {
    /** 営業の承認待ち。 */
    PENDING,
    APPROVED,
    REJECTED,
    /** 集荷の実績があるので自動の手続きを受け付けず、有人対応へ引き継いだ（B-INV-07。Bolt 66）。 */
    ESCALATED
}
