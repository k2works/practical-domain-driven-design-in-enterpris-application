package com.example.cargotracker.quotation.interfaces.api;

import java.util.List;
import java.util.Objects;

/** 予約の変更の再見積りの結果（Bolt 100-1）。 */
public sealed interface AmendmentRequoteResult {

    /**
     * 再見積りして提示した（荷主の再承認を待つ）。
     *
     * @param quotationNo 新しい見積りの見積り番号
     */
    record Requoted(int quotationNo) implements AmendmentRequoteResult {}

    /**
     * 入力に不足や誤りがあり、何も変えなかった。
     *
     * @param violations 不足と誤り
     */
    record Invalid(List<Violation> violations) implements AmendmentRequoteResult {

        public Invalid {
            violations = List.copyOf(violations);
        }
    }

    /**
     * 業務の規則で受け付けなかった。
     *
     * @param reason 理由（この型の定数）
     */
    record Rejected(String reason) implements AmendmentRequoteResult {

        /** 輸送要求が予約確定済みでない。 */
        public static final String TRANSPORT_REQUEST_NOT_BOOKED = "TRANSPORT_REQUEST_NOT_BOOKED";

        /** 見積りが荷主の承認済みでない（すでに置き換えた、失効、承認待ちなど）。 */
        public static final String NOT_APPROVED = "NOT_APPROVED";

        /** 割り当てた経路が再設計要で、再設計の確定を待つ。 */
        public static final String ROUTE_REDESIGN_REQUIRED = "ROUTE_REDESIGN_REQUIRED";

        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** 業務番号の輸送要求か、見積り番号の見積りがない。 */
    record NotFound() implements AmendmentRequoteResult {}

    /** 輸送要求の荷主企業が操作者の担当企業でない。 */
    record OutOfScope() implements AmendmentRequoteResult {}

    /** 見積りを読み込んだ後に、ほかの利用者が先に更新した。 */
    record Conflict() implements AmendmentRequoteResult {}

    /**
     * 入力の不足と誤りの 1 件。
     *
     * @param item 項目の名前（PRICING_LINES・CURRENCY・EXPIRES_AT など）
     * @param reason 理由の名前（MISSING・AMOUNT_NOT_POSITIVE など）
     * @param lineNo 料金明細の行の番号（1 から。明細の行でなければ 0）
     */
    record Violation(String item, String reason, int lineNo) {}
}
