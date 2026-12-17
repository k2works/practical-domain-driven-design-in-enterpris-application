package com.example.cargotracker.booking.interfaces.web;

import com.example.cargotracker.booking.application.internal.commands.RequoteAmendmentCommand;
import com.example.cargotracker.platform.web.DateTimeDisplay;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;

/**
 * S-24 の料金に影響する変更の再見積りの入力の読み取り（US-05 AC4。Bolt 100-2）。料金明細は同じ名前の入力の並び（内容・金額・参照した
 * 契約条件）で受け、内容と金額がどちらも空の行は無視する。数や日時の形の誤りはここで示し、内容の検証（不足・桁・期限など）は見積りの
 * 公開 API の結果で示す。
 *
 * @param lines 料金明細
 * @param expiresAt 有効期限（空ならなし）
 * @param problems 形の誤り（空なら読めた）
 */
record AmendmentRequoteFormConverter(
        List<RequoteAmendmentCommand.Line> lines, UtcInstant expiresAt, List<String> problems) {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT);

    static AmendmentRequoteFormConverter read(
            List<String> descriptions, List<String> amounts, List<String> references, String expiresAt) {
        List<String> problems = new ArrayList<>();
        List<RequoteAmendmentCommand.Line> lines = new ArrayList<>();
        for (int i = 0; i < Math.max(descriptions.size(), amounts.size()); i++) {
            String description = at(descriptions, i);
            String amount = at(amounts, i);
            if (description.isBlank() && amount.isBlank()) {
                continue;
            }
            lines.add(new RequoteAmendmentCommand.Line(
                    description, amount(amount, i + 1, problems), blankToNull(at(references, i))));
        }
        return new AmendmentRequoteFormConverter(lines, expiresAt(expiresAt, problems), List.copyOf(problems));
    }

    private static BigDecimal amount(String text, int lineNo, List<String> problems) {
        if (text.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(text.strip().replace(",", ""));
        } catch (NumberFormatException _) {
            problems.add("明細 " + lineNo + " の金額は数で入力してください（3,200.00 のように小数点以下 2 桁まで）");
            return null;
        }
    }

    private static UtcInstant expiresAt(String text, List<String> problems) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return new UtcInstant(LocalDateTime.parse(text.strip(), DATE_TIME)
                    .atZone(DateTimeDisplay.ZONE)
                    .toInstant());
        } catch (DateTimeParseException _) {
            problems.add("有効期限は 2026-11-02 09:00 の形（日本時間）で入力してください");
            return null;
        }
    }

    private static String at(List<String> values, int index) {
        return index < values.size() && values.get(index) != null ? values.get(index) : "";
    }

    private static String blankToNull(String text) {
        return text.isBlank() ? null : text;
    }
}
