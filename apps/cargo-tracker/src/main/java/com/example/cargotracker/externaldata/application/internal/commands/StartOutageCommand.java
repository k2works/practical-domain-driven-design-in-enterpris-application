package com.example.cargotracker.externaldata.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 連携停止の開始のコマンド。S-18 で、データ責任者が情報源の停止の開始を記録する入力（Bolt 77、CP-77-2）。開始の時刻は過去も入れられ、未来は
 * サービスが断る。
 *
 * @param dataSourceId 情報源 ID
 * @param startedAt 開始の時刻
 */
@Command
public record StartOutageCommand(UUID dataSourceId, Instant startedAt) {

    public StartOutageCommand {
        Objects.requireNonNull(dataSourceId, "dataSourceId");
        Objects.requireNonNull(startedAt, "startedAt");
    }
}
