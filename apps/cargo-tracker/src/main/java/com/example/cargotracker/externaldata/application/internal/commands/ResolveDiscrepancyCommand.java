package com.example.cargotracker.externaldata.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import java.util.UUID;

/**
 * 手動情報との差異に対応を記録する（Bolt 79、US-15 AC4、CP-79-1）。
 *
 * @param outageId 復旧照合のある停止期間 ID
 * @param discrepancyNo 差異の番号
 * @param resolution 対応の記録（何をしたか・なぜ問題ないか。必須、4000 文字まで）
 */
@Command
public record ResolveDiscrepancyCommand(UUID outageId, int discrepancyNo, String resolution) {}
