package com.example.cargotracker.quotation.application.internal.commands;

import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationInput;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.shared.annotation.ddd.Command;
import java.util.Objects;

/**
 * 予約の変更（料金に影響する）の再見積りのコマンド（US-05 AC4。Bolt 100-1）。予約が合意している見積りを、予約版が持つ見積り ID で指す
 * （予約版は見積り番号を持たない）。旧版を置換済みにして、次の見積り番号の新しい見積りを作って算出し、そのまま提示する。
 *
 * @param number 業務番号
 * @param quotationId 置き換える（予約が合意している）見積りの ID
 * @param input 新しい見積りの入力（料金明細・通貨・有効期限。経路方針は旧版から引き継ぐので使わない）
 */
@Command
public record RequoteForAmendmentCommand(TransportRequestNumber number, QuotationId quotationId, QuotationInput input) {

    public RequoteForAmendmentCommand {
        Objects.requireNonNull(number, "number");
        Objects.requireNonNull(quotationId, "quotationId");
        Objects.requireNonNull(input, "input");
    }
}
