package com.example.cargotracker.quotation.interfaces.api;

import java.util.Objects;

/**
 * 経路の差し替えの結果（見積りの公開 API。Bolt 84-1）。
 */
public sealed interface RouteReplacementReceipt {

    /** 差し替えた（見積りは荷主承認待ち。承認済みだったときは承認を取り消した）。 */
    record Replaced() implements RouteReplacementReceipt {}

    /** 同じ新しい経路版をすでに割り当てている（DE-34 の再配信。何もしなかった）。 */
    record AlreadyReplaced() implements RouteReplacementReceipt {}

    /**
     * 差し替えなかった（業務の理由）。
     *
     * @param reason 理由の名前（このレコードの定数のどれか。公開 API の契約で、見積りのドメインの値の名前とは独立に決める）
     */
    record NotReplaced(String reason) implements RouteReplacementReceipt {

        /** 見積りが見つからない。 */
        public static final String QUOTATION_NOT_FOUND = "QUOTATION_NOT_FOUND";

        /** 経路版を割り当てていない見積り。 */
        public static final String NOT_REPLACEABLE = "NOT_REPLACEABLE";

        /** 見積りが置換済み・失効・無効（記録）。 */
        public static final String RETIRED = "RETIRED";

        /** 割り当て済みの経路版が、差し替え前として伝えられた経路版と一致しない。 */
        public static final String PREVIOUS_VERSION_MISMATCH = "PREVIOUS_VERSION_MISMATCH";

        /** 予約が確定している（予約の経路版の更新は Bolt 84-2）。 */
        public static final String ALREADY_BOOKED = "ALREADY_BOOKED";

        /** 依頼が不正（区間がない・経路版番号が 1 未満・到着が出発より後でない区間など）。再配信しても変わらないため例外にしない。 */
        public static final String INVALID_REQUEST = "INVALID_REQUEST";

        public NotReplaced {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
