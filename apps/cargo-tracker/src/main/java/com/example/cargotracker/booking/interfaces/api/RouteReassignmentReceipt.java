package com.example.cargotracker.booking.interfaces.api;

import java.util.Objects;

/**
 * 経路の割当て直しの受領（予約の公開 API。Bolt 84-2）。{@link TransportPhaseNotificationReceipt} と同じ形。
 */
public sealed interface RouteReassignmentReceipt {

    /** 新しい経路版を指す予約版を足した。 */
    record Reassigned() implements RouteReassignmentReceipt {}

    /** すでに同じ新しい経路版を指している（再通知。何もしなかった）。 */
    record AlreadyReassigned() implements RouteReassignmentReceipt {}

    /**
     * 割り当てなかった（再配信で直らない理由）。
     *
     * @param reason 理由の名前（このレコードの定数のどれか。公開 API の契約で、予約のドメインの値の名前とは独立に決める）
     */
    record NotReassigned(String reason) implements RouteReassignmentReceipt {

        /** その見積りの予約がない（予約を確定していない見積りでは正常）。 */
        public static final String BOOKING_NOT_FOUND = "BOOKING_NOT_FOUND";

        /** 取消済みの予約。 */
        public static final String BOOKING_CANCELLED = "BOOKING_CANCELLED";

        /** 配送完了の予約。 */
        public static final String BOOKING_COMPLETED = "BOOKING_COMPLETED";

        /** 変更中の予約。 */
        public static final String BOOKING_UNDER_AMENDMENT = "BOOKING_UNDER_AMENDMENT";

        /** 現在の合意の経路版が、差し替え前として伝えられた経路版と一致しない。 */
        public static final String PREVIOUS_VERSION_MISMATCH = "PREVIOUS_VERSION_MISMATCH";

        public static final String AMENDMENT_NOT_PENDING = "AMENDMENT_NOT_PENDING";

        public NotReassigned {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
