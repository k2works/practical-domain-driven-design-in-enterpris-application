package com.example.cargotracker.booking.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.Objects;

/**
 * 変更中の予約を確定済みに戻す（US-05 AC4。Bolt 99-1）。
 *
 * @param trackingNumber 追跡番号の表記
 * @param expectedVersion 期待版（確定の画面を開いたときの予約の版。B-INV-09）
 * @param operator 確定する営業担当者
 */
@Command
public record ConfirmAmendmentCommand(String trackingNumber, long expectedVersion, AuthenticatedActor operator) {

    public ConfirmAmendmentCommand {
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(operator, "operator");
    }
}
