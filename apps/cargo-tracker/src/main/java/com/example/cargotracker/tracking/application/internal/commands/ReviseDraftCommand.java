package com.example.cargotracker.tracking.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.util.Objects;

/**
 * 追跡管理者が採用の前の下書き実績を直すコマンド（US-13 AC4。Bolt 75）。直す人はログインした操作者。
 *
 * @param trackingNumber 追跡番号
 * @param expectedVersion 画面を開いたときの追跡記録の版（違えば競合）
 * @param milestoneNo 対象の実績番号
 * @param value 直した後の値
 */
@Command
public record ReviseDraftCommand(
        TrackingNumber trackingNumber, long expectedVersion, int milestoneNo, CorrectedMilestoneValue value) {

    public ReviseDraftCommand {
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(value, "value");
    }
}
