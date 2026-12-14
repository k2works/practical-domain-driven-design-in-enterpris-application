package com.example.cargotracker.routing.application.internal.commands;

import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.UtcInstant;

/**
 * 予約の変更の承認を受けて、確定した経路版を再設計要にする（US-05 AC4。Bolt 99-2）。
 *
 * @param number 経路設計案件の番号
 * @param routeVersionNo 予約が合意している経路版の番号
 * @param requestedAt 依頼の時刻（予約の承認の時刻）
 */
@Command
public record RequestAmendmentRedesignCommand(RoutingCaseNumber number, int routeVersionNo, UtcInstant requestedAt) {}
