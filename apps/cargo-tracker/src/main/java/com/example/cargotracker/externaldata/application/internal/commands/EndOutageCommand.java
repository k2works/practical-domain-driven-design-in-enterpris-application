package com.example.cargotracker.externaldata.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 連携停止の復旧のコマンド。S-18 で、データ責任者が停止の終わり（復旧）を記録する入力（Bolt 77、CP-77-2）。復旧の時刻は開始より後で、未来は
 * サービスが断る。
 *
 * @param outageId 停止期間 ID
 * @param endedAt 復旧の時刻
 */
@Command
public record EndOutageCommand(UUID outageId, Instant endedAt) {

    public EndOutageCommand {
        Objects.requireNonNull(outageId, "outageId");
        Objects.requireNonNull(endedAt, "endedAt");
    }
}
