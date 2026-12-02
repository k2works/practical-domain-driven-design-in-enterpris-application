package com.example.cargotracker.externaldata.interfaces.web;

import com.example.cargotracker.platform.web.DateTimeDisplay;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Optional;
import org.springframework.validation.BindingResult;

/**
 * S-18 の入力の変換（Bolt 77）。日本時間の「2026-12-02 10:00」の形の文字列を時点にし、形式の誤りは欄の誤りとして記録する。日時の書式を持てるのは
 * 変換だけ（画面の層の規則）。
 */
final class OutageFormConverter {

    static final String TIME_FORMAT_MESSAGE = "2026-12-02 10:00 の形（日本時間）で入力してください。";

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT);

    private OutageFormConverter() {}

    /**
     * 時刻を変換する。空と形式の誤りは欄の誤りにして空を返す。
     *
     * @param text 入力
     * @param field 欄の名前
     * @param errors 誤りの記録先
     * @return 時点（誤りのときは空）
     */
    static Optional<Instant> time(String text, String field, BindingResult errors) {
        if (text == null || text.isBlank()) {
            errors.rejectValue(field, field + ".required", "入力してください。");
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDateTime.parse(text.strip(), TIME_FORMAT)
                    .atZone(DateTimeDisplay.ZONE)
                    .toInstant());
        } catch (DateTimeParseException _) {
            errors.rejectValue(field, field + ".format", TIME_FORMAT_MESSAGE);
            return Optional.empty();
        }
    }
}
