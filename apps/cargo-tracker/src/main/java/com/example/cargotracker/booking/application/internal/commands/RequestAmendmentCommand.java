package com.example.cargotracker.booking.application.internal.commands;

import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.Objects;

/**
 * 本予約の後の変更・取消しを申請する（US-05 AC3。Bolt 64）。
 *
 * @param trackingNumber 追跡番号の表記
 * @param expectedVersion 期待版（申請の画面を開いたときの予約の版。B-INV-09）
 * @param kind 種類
 * @param detail 内容と理由
 * @param operator 申請する荷主担当者
 */
@Command
public record RequestAmendmentCommand(
        String trackingNumber, long expectedVersion, AmendmentKind kind, String detail, AuthenticatedActor operator) {

    public RequestAmendmentCommand {
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(operator, "operator");
    }
}
