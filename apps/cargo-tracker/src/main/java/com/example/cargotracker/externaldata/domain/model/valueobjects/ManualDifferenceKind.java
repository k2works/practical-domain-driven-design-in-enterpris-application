package com.example.cargotracker.externaldata.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 手動情報との差異の種類。復旧の後に受信した原本と手動情報を突き合わせて見つかる差異の種類で、手動情報に対応する採用の原本がない場合と、対応する原本と内容が
 * 違う場合の 2 つ（Bolt 78、US-15 AC3、CP-78-3）。受信記録の分類の差異（{@link Classification#DISCREPANCY}）とは別の語。
 */
@ValueObject
public enum ManualDifferenceKind {
    /** 手動情報に対応する採用の原本がない。 */
    NO_ORIGINAL,
    /** 対応する採用の原本と内容が違う。 */
    VALUE_DIFFERS
}
