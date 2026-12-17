package com.example.cargotracker.externaldata.application.internal.commands;

import com.example.cargotracker.shared.annotation.ddd.Command;
import java.util.UUID;

/**
 * 復旧照合を完了にする（Bolt 79、US-15 AC4、CP-79-2）。
 *
 * @param outageId 復旧照合のある停止期間 ID
 */
@Command
public record CompleteReconciliationCommand(UUID outageId) {}
