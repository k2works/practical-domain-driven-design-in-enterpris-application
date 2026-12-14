package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequoteRefusal;
import java.util.List;
import java.util.Objects;

/** 料金に影響する変更の再見積りの結果（US-05 AC4。Bolt 100-2）。 */
public sealed interface AmendmentRequoteOutcome {

    /**
     * 再見積りして提示した（荷主の再承認を待つ）。
     *
     * @param quotationNo 新しい見積りの見積り番号
     */
    record Requoted(int quotationNo) implements AmendmentRequoteOutcome {}

    /**
     * 入力に不足や誤りがあり、何も変えなかった。
     *
     * @param violations 不足と誤り
     */
    record Invalid(List<Violation> violations) implements AmendmentRequoteOutcome {

        public Invalid {
            violations = List.copyOf(violations);
        }
    }

    /**
     * 予約が依頼を受けない（変更中でない、再見積りが要らない、経路の対応が先）。
     *
     * @param refusal 理由
     */
    record Refused(AmendmentRequoteRefusal refusal) implements AmendmentRequoteOutcome {

        public Refused {
            Objects.requireNonNull(refusal, "refusal");
        }
    }

    /**
     * 見積りが受け付けなかった（荷主の承認済みでない、割り当てた経路が再設計要、輸送要求が予約確定済みでない）。
     *
     * @param reason 理由（見積りの公開 API の理由の名前）
     */
    record QuotationRefused(String reason) implements AmendmentRequoteOutcome {

        public QuotationRefused {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** 見積りを読み込んだ後に、ほかの利用者が先に更新した。 */
    record Conflict() implements AmendmentRequoteOutcome {}

    /** 古い画面からの依頼（予約が期待版と違う。B-INV-09）。 */
    record Stale() implements AmendmentRequoteOutcome {}

    /** 追跡番号の予約か、置き換える見積りがない。 */
    record NotFound() implements AmendmentRequoteOutcome {}

    /** 担当企業の外の予約。画面は存在しない予約と同じ 404 にし、試行を記録する。 */
    record OutOfScope() implements AmendmentRequoteOutcome {}

    record Forbidden() implements AmendmentRequoteOutcome {}

    /**
     * 入力の不足と誤りの 1 件。
     *
     * @param item 項目の名前（PRICING_LINES・CURRENCY・EXPIRES_AT など）
     * @param reason 理由の名前（MISSING・AMOUNT_NOT_POSITIVE など）
     * @param lineNo 料金明細の行の番号（1 から。明細の行でなければ 0）
     */
    record Violation(String item, String reason, int lineNo) {}
}
