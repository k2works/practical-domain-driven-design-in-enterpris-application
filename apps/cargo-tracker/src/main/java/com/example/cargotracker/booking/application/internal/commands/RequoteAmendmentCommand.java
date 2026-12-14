package com.example.cargotracker.booking.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * 料金に影響する変更で変更中になった予約の、合意している見積りの再見積り（US-05 AC4。Bolt 100-2）。営業担当者が新しい料金明細・通貨・
 * 有効期限を入力する。経路方針は旧版から引き継ぐので入力しない。
 *
 * @param trackingNumber 追跡番号の表記
 * @param expectedVersion 期待版（S-24 を開いたときの予約の版。B-INV-09）
 * @param lines 料金明細（入力の順）
 * @param currency 通貨の名前（なければ null）
 * @param expiresAt 新しい見積りの有効期限（なければ null）
 * @param operator 再見積りする営業担当者
 */
@Command
public record RequoteAmendmentCommand(
        String trackingNumber,
        long expectedVersion,
        List<Line> lines,
        String currency,
        UtcInstant expiresAt,
        AuthenticatedActor operator) {

    public RequoteAmendmentCommand {
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(operator, "operator");
        lines = List.copyOf(lines);
    }

    /**
     * 料金明細の 1 行。
     *
     * @param description 内容
     * @param amount 金額
     * @param contractReference 参照した契約条件（任意）
     */
    public record Line(String description, BigDecimal amount, String contractReference) {}
}
