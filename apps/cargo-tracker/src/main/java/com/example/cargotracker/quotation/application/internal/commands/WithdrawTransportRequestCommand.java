package com.example.cargotracker.quotation.application.internal.commands;

import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import java.util.Objects;

/**
 * 本予約の前に、見積依頼を取り下げるコマンド（US-05 AC2。Bolt 63）。
 *
 * @param number 業務番号
 * @param shipperCompanyId 荷主企業（自社の輸送要求だけを取り下げられる。照会を荷主企業で絞る。Q-INV-08）
 * @param withdrawnBy 取り下げる荷主担当者
 * @param baseVersionNo 荷主が見ていた版番号。現在の版でなければ受け付けない
 * @param reason 取下げの理由（必須）
 */
@Command
public record WithdrawTransportRequestCommand(
        TransportRequestNumber number,
        CompanyId shipperCompanyId,
        UserId withdrawnBy,
        int baseVersionNo,
        String reason) {

    public WithdrawTransportRequestCommand {
        Objects.requireNonNull(number, "number");
        Objects.requireNonNull(shipperCompanyId, "shipperCompanyId");
        Objects.requireNonNull(withdrawnBy, "withdrawnBy");
        Objects.requireNonNull(reason, "reason");
    }
}
