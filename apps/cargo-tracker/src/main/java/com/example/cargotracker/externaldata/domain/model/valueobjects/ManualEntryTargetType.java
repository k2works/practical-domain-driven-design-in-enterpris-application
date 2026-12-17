package com.example.cargotracker.externaldata.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 手動情報の対象の種類。連携停止中に入れる手動情報が、航海か主要実績のどちらについての情報かを示す（Bolt 77、US-15 AC1、CP-77-3）。
 * 対象のキーは種類ごとに航海番号か追跡番号で、形式だけを確かめる。
 */
@ValueObject
public enum ManualEntryTargetType {
    /** 航海（対象のキーは航海番号）。 */
    VOYAGE,
    /** 主要実績（対象のキーは追跡番号）。 */
    MILESTONE
}
