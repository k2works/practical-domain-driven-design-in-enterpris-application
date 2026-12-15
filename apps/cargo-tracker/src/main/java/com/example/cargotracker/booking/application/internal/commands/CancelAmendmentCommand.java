package com.example.cargotracker.booking.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.Objects;

/**
 * 変更中の予約を、変更前の合意のまま確定済みに戻す（US-05 AC4 の取りやめ。Bolt 101-1）。
 *
 * @param trackingNumber 追跡番号の表記
 * @param expectedVersion 期待版（取りやめの画面を開いたときの予約の版。B-INV-09）
 * @param operator 取りやめる営業担当者
 */
@Command
public record CancelAmendmentCommand(String trackingNumber, long expectedVersion, AuthenticatedActor operator) {

    public CancelAmendmentCommand {
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(operator, "operator");
    }
}
