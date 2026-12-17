package com.example.cargotracker.tracking.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.util.Objects;

/**
 * 追跡管理者が理由を付けて主要実績の訂正を登録するコマンド（US-13 AC2・AC3。Bolt 73）。登録者はログインした操作者。
 *
 * @param trackingNumber 追跡番号
 * @param expectedVersion 画面を開いたときの追跡記録の版（違えば競合）
 * @param milestoneNo 対象の実績番号
 * @param value 訂正の値
 * @param reason 理由（空白だけは集約が拒否する）
 */
@Command
public record RegisterCorrectionCommand(
        TrackingNumber trackingNumber,
        long expectedVersion,
        int milestoneNo,
        CorrectedMilestoneValue value,
        String reason) {

    public RegisterCorrectionCommand {
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(reason, "reason");
    }
}
