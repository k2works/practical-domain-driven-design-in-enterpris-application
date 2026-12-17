package com.example.cargotracker.externaldata.application.internal.commands;

import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.shared.annotation.ddd.Command;
import java.util.Objects;
import java.util.UUID;

/**
 * 手動情報の登録のコマンド。S-18 で、データ責任者が続いている停止に出典を示して手動情報を入れる入力（Bolt 77、US-15 AC1、CP-77-3）。入力者と
 * 入力時刻と仮の状態はサービスが入れる。内容と出典の誤りは入力の規則が断る。
 *
 * @param outageId 停止期間 ID
 * @param targetType 対象の種類
 * @param targetKey 対象のキー（航海番号か追跡番号）
 * @param valueSummary 内容の文
 * @param sourceRef 出典の参照
 */
@Command
public record RegisterManualEntryCommand(
        UUID outageId, ManualEntryTargetType targetType, String targetKey, String valueSummary, String sourceRef) {

    public RegisterManualEntryCommand {
        Objects.requireNonNull(outageId, "outageId");
        Objects.requireNonNull(targetType, "targetType");
    }
}
