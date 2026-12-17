package com.example.cargotracker.booking.interfaces.web;

import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequoteOutcome;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequoteRefusal;
import java.util.Map;
import java.util.stream.Collectors;

/** S-24 の再見積りの結果の文言（US-05 AC4。Bolt 100-2）。理由と直し方を示す。 */
final class AmendmentRequoteMessages {

    private static final Map<String, String> ITEMS =
            Map.of("PRICING_LINES", "料金明細", "CURRENCY", "通貨", "EXPIRES_AT", "有効期限");

    private static final Map<String, String> REASONS = Map.ofEntries(
            Map.entry("MISSING", "を入力してください"),
            Map.entry("TOO_MANY", "が多すぎます（料金明細は 10 行まで）"),
            Map.entry("DESCRIPTION_MISSING", "の内容を入力してください"),
            Map.entry("DESCRIPTION_TOO_LONG", "の内容は 200 文字までです"),
            Map.entry("AMOUNT_MISSING", "の金額を入力してください"),
            Map.entry("AMOUNT_NOT_POSITIVE", "の金額は 0 より大きくしてください"),
            Map.entry("AMOUNT_TOO_LARGE", "の金額が大きすぎます"),
            Map.entry("TOTAL_TOO_LARGE", "の金額が大きすぎます"),
            Map.entry("AMOUNT_TOO_MANY_DECIMALS", "の金額は小数点以下 2 桁までです"),
            Map.entry("REFERENCE_TOO_LONG", "の参照した契約条件は 200 文字までです"),
            Map.entry("NOT_AFTER_CALCULATION", "は算出の時刻より後にしてください"));

    private static final Map<String, String> QUOTATION_REFUSALS = Map.of(
            "NOT_APPROVED", "合意している見積りが荷主の承認済みでないため、再見積りできません（すでに置き換えたか、荷主の承認を待っています）",
            "ROUTE_REDESIGN_REQUIRED", "割り当てた経路が再設計要のため、再見積りできません。経路の再設計の確定が先です");

    private AmendmentRequoteMessages() {}

    /**
     * 画面に出す結果。
     *
     * @param key フラッシュ属性の名前（{@code result} か {@code problem}）
     * @param text 文言
     */
    record Notice(String key, String text) {}

    /** 例外にしない結果の文言。担当外・見つからない・権限なしは、呼び手が例外にする。 */
    static Notice notice(AmendmentRequoteOutcome outcome) {
        return switch (outcome) {
            case AmendmentRequoteOutcome.Requoted requoted ->
                new Notice("result", "見積 " + requoted.quotationNo() + " を算出して荷主に提示しました。荷主の再承認の後に、変更を確定できます");
            case AmendmentRequoteOutcome.Invalid invalid -> new Notice("problem", violations(invalid));
            case AmendmentRequoteOutcome.Refused refused -> new Notice("problem", refusal(refused.refusal()));
            case AmendmentRequoteOutcome.QuotationRefused refused ->
                new Notice(
                        "problem",
                        QUOTATION_REFUSALS.getOrDefault(refused.reason(), "再見積りできません（理由: " + refused.reason() + "）"));
            case AmendmentRequoteOutcome.Conflict _, AmendmentRequoteOutcome.Stale _ ->
                new Notice("problem", BookingViews.STALE_NOTICE);
            case AmendmentRequoteOutcome.NotFound _,
                    AmendmentRequoteOutcome.OutOfScope _,
                    AmendmentRequoteOutcome.Forbidden _ -> throw new IllegalArgumentException("画面に出さない結果: " + outcome);
        };
    }

    private static String refusal(AmendmentRequoteRefusal refusal) {
        return switch (refusal) {
            case NOT_UNDER_AMENDMENT -> "この予約は変更中ではありません";
            case NO_PRICE_REQUOTE_NEEDED -> "料金の再見積りは要りません（料金に影響しない変更か、すでに荷主の再承認を受けています）";
            case ROUTE_NOT_RESOLVED -> "経路の再設計の確定がまだ届いていないため、再見積りできません。経路が先です";
        };
    }

    private static String violations(AmendmentRequoteOutcome.Invalid invalid) {
        return invalid.violations().stream()
                .map(violation -> subject(violation) + REASONS.getOrDefault(violation.reason(), "に誤りがあります"))
                .collect(Collectors.joining("。"));
    }

    private static String subject(AmendmentRequoteOutcome.Violation violation) {
        String item = ITEMS.getOrDefault(violation.item(), "入力");
        return violation.lineNo() > 0 ? item + " " + violation.lineNo() + " 行目" : item;
    }
}
