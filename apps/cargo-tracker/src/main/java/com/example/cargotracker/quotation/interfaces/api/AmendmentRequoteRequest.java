package com.example.cargotracker.quotation.interfaces.api;

import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 予約の変更の再見積りの依頼（Bolt 100-1）。経路方針は旧版から引き継ぐので入力に持たない。
 *
 * @param transportRequestNumber 業務番号の表記
 * @param quotationId 置き換える（予約が合意している）見積りの ID
 * @param lines 料金明細（入力の順）
 * @param currency 通貨（USD・EUR・JPY の名前。なければ null）
 * @param expiresAt 新しい見積りの有効期限（なければ null）
 * @param operator 操作者（営業担当者。担当企業の判定に使う）
 */
public record AmendmentRequoteRequest(
        String transportRequestNumber,
        UUID quotationId,
        List<Line> lines,
        String currency,
        UtcInstant expiresAt,
        AuthenticatedActor operator) {

    public AmendmentRequoteRequest {
        Objects.requireNonNull(transportRequestNumber, "transportRequestNumber");
        Objects.requireNonNull(quotationId, "quotationId");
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
