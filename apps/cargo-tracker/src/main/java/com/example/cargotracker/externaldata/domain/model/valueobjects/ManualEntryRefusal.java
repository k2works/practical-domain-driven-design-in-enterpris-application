package com.example.cargotracker.externaldata.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 手動情報を受け付けない理由。入力の規則が見分ける業務の理由で、画面の文は持たない（Bolt 77、CP-77-3）。
 */
@ValueObject
public enum ManualEntryRefusal {
    /** 対象のキーの形式が違う（航海番号は空か 30 文字超、追跡番号は追跡番号の形でない）。 */
    TARGET_KEY_FORMAT,
    /** 内容の文が空。 */
    VALUE_BLANK,
    /** 内容の文が 4000 文字を超える。 */
    VALUE_TOO_LONG,
    /** 出典の参照が空（BR-08 は出典を必須にする）。 */
    SOURCE_REF_BLANK,
    /** 出典の参照が 200 文字を超える。 */
    SOURCE_REF_TOO_LONG
}
