package com.example.cargotracker.routing.application.internal.commands;

import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import com.example.cargotracker.shared.annotation.ddd.Command;
import com.example.cargotracker.shared.domain.UserId;
import java.util.Objects;

/**
 * 経路設計者が再設計要の経路について再設計を始めるコマンド（US-08 AC3。Bolt 83）。役割は認証の主体から渡す（集約でも確かめる）。
 *
 * @param number 案件番号
 * @param expectedVersion 画面を開いたときの案件の版（違えば競合）
 * @param operator 操作者（ログインした利用者）
 * @param routeDesigner 操作者が経路設計者の役割を持つか
 */
@Command
public record StartRedesignCommand(
        RoutingCaseNumber number, long expectedVersion, UserId operator, boolean routeDesigner) {

    public StartRedesignCommand {
        Objects.requireNonNull(number, "number");
        Objects.requireNonNull(operator, "operator");
    }
}
