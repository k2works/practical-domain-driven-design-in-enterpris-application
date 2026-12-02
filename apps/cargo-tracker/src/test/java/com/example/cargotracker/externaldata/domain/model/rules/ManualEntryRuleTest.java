package com.example.cargotracker.externaldata.domain.model.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryRefusal;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 手動情報の入力の規則（Bolt 77、CP-77-3。対象のキーは形式だけを確かめる）。 */
class ManualEntryRuleTest {

    private static final String TRACKING = "CTABCDEFGH2345";

    @Test
    void 航海番号と内容と出典がそろえば受け付ける() {
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.VOYAGE, "V2026-001", "JPTYO 出港", "電話 12/02 10:00"))
                .isEmpty();
    }

    @Test
    void 主要実績は追跡番号の形で受け付ける() {
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.MILESTONE, TRACKING, "積み込み済み", "メール"))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "CT123", "ct abcdefgh2345", "CTABCDEFGH234O"})
    void 追跡番号の形でない主要実績のキーは断る(String key) {
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.MILESTONE, key, "内容", "出典"))
                .contains(ManualEntryRefusal.TARGET_KEY_FORMAT);
    }

    @Test
    void 航海番号が空か長すぎれば断る() {
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.VOYAGE, " ", "内容", "出典"))
                .contains(ManualEntryRefusal.TARGET_KEY_FORMAT);
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.VOYAGE, "V".repeat(31), "内容", "出典"))
                .contains(ManualEntryRefusal.TARGET_KEY_FORMAT);
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.VOYAGE, "V".repeat(30), "内容", "出典"))
                .isEmpty();
    }

    @Test
    void 内容は必須で4000文字まで() {
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.VOYAGE, "V1", " ", "出典"))
                .contains(ManualEntryRefusal.VALUE_BLANK);
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.VOYAGE, "V1", "あ".repeat(4001), "出典"))
                .contains(ManualEntryRefusal.VALUE_TOO_LONG);
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.VOYAGE, "V1", "あ".repeat(4000), "出典"))
                .isEmpty();
    }

    @Test
    void 出典は必須で200文字まで() {
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.VOYAGE, "V1", "内容", ""))
                .contains(ManualEntryRefusal.SOURCE_REF_BLANK);
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.VOYAGE, "V1", "内容", "あ".repeat(201)))
                .contains(ManualEntryRefusal.SOURCE_REF_TOO_LONG);
        assertThat(ManualEntryRule.refusalOf(ManualEntryTargetType.VOYAGE, "V1", "内容", "あ".repeat(200)))
                .isEqualTo(Optional.empty());
    }
}
