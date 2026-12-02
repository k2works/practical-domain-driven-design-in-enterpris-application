package com.example.cargotracker.externaldata.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 復旧照合の状態。照合中と完了の 2 つで、照合を始めると照合中になり、差異の確認が済むと完了になる（Bolt 78、US-15 AC3、CP-78-1。完了にするのは Bolt 79）。
 */
@ValueObject
public enum ReconciliationStatus {
    /** 照合中（差異の確認が済んでいない）。 */
    IN_PROGRESS,
    /** 完了（全件の分類・件数の一致・差異の確認が済んだ。ED-INV-05）。 */
    COMPLETED
}
