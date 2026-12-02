package com.example.cargotracker.externaldata.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import java.util.UUID;

/**
 * 復旧照合を始める（Bolt 78、US-15 AC3）。
 *
 * @param outageId 復旧を記録した停止期間 ID
 * @param expectedCount 期待する件数（データ責任者が提供元の知らせを見て入力する。0 以上）
 */
@Command
public record StartReconciliationCommand(UUID outageId, int expectedCount) {}
