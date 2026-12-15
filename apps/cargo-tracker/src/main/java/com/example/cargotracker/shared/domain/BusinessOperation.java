package com.example.cargotracker.shared.domain;

/**
 * 監査記録に残す業務の重要操作（US-17 AC1、ADR-028）。名前は監査記録の {@code action} に書き、対象の種類は {@code target_type} に書く。
 * 操作を足すときは、アクセス・監査（identity）の操作の値と画面の名前を合わせて足す。
 */
public enum BusinessOperation {
    /** 見積依頼の審査の承認（版は審査した版番号）。 */
    TRANSPORT_REQUEST_APPROVED(ScopedResourceKind.TRANSPORT_REQUEST),
    /** 見積依頼の差戻し（版は審査した版番号）。 */
    TRANSPORT_REQUEST_SENT_BACK(ScopedResourceKind.TRANSPORT_REQUEST),
    /** 見積りの提示（ID は {@code 業務番号/見積り番号}、版は見積り番号）。 */
    QUOTATION_PRESENTED(ScopedResourceKind.QUOTATION),
    /** 荷主の条件の変更と、差戻しの後の出し直し（版は新しい版番号）。 */
    TRANSPORT_REQUEST_REVISED(ScopedResourceKind.TRANSPORT_REQUEST),
    /** 荷主の取下げ（版は取り下げた版番号）。 */
    TRANSPORT_REQUEST_WITHDRAWN(ScopedResourceKind.TRANSPORT_REQUEST),
    /** 荷主の見積りと経路の承認（版は承認した経路版番号。経路の差し替えの後の再承認を別の記録にする）。 */
    QUOTATION_APPROVED(ScopedResourceKind.QUOTATION),
    /** 荷主の見積りの辞退（版は見積り番号）。 */
    QUOTATION_DECLINED(ScopedResourceKind.QUOTATION),
    /** 経路の確定（ID は案件番号、版は経路版番号）。 */
    ROUTE_CONFIRMED(ScopedResourceKind.ROUTING_CASE),
    BOOKING_CONFIRMED(ScopedResourceKind.BOOKING),
    BOOKING_CHANGE_REQUESTED(ScopedResourceKind.BOOKING),
    BOOKING_CANCELLATION_REQUESTED(ScopedResourceKind.BOOKING),
    BOOKING_CHANGE_APPROVED(ScopedResourceKind.BOOKING),
    BOOKING_CHANGE_REJECTED(ScopedResourceKind.BOOKING),
    BOOKING_CANCELLATION_APPROVED(ScopedResourceKind.BOOKING),
    BOOKING_CANCELLATION_REJECTED(ScopedResourceKind.BOOKING),
    /** 変更中の予約を営業が確定済みに戻す（ID は追跡番号、版は確定した予約版番号。Bolt 99-1）。 */
    BOOKING_AMENDMENT_CONFIRMED(ScopedResourceKind.BOOKING),
    /** 変更中の予約を営業が変更前の合意のまま確定済みに戻す（ID は追跡番号、版は取りやめを確定した予約版番号。Bolt 101-1）。 */
    BOOKING_AMENDMENT_CANCELLED(ScopedResourceKind.BOOKING),
    MILESTONE_REGISTERED(ScopedResourceKind.TRACKING_RECORD),
    MILESTONE_ADOPTED(ScopedResourceKind.TRACKING_RECORD),
    CORRECTION_REGISTERED(ScopedResourceKind.TRACKING_RECORD),
    CORRECTION_APPROVED(ScopedResourceKind.TRACKING_RECORD),
    CORRECTION_DISMISSED(ScopedResourceKind.TRACKING_RECORD);

    private final ScopedResourceKind targetKind;

    BusinessOperation(ScopedResourceKind targetKind) {
        this.targetKind = targetKind;
    }

    public ScopedResourceKind targetKind() {
        return targetKind;
    }
}
