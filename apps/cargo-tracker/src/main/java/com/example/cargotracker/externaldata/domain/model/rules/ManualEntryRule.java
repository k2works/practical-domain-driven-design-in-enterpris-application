package com.example.cargotracker.externaldata.domain.model.rules;

import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryRefusal;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.externaldata.domain.model.valueobjects.TrackingNumberValue;
import com.example.cargotracker.externaldata.domain.model.valueobjects.VoyageValues;
import com.example.cargotracker.shared.annotation.ddd.DomainRule;
import java.util.Objects;
import java.util.Optional;

/**
 * 手動情報の入力の規則。出典の参照・内容の文・対象のキーを確かめる（Bolt 77、ED-INV-04、BR-08、CP-77-3）。入力者・入力時刻・仮の状態は
 * システムが入れるので、ここでは確かめない。長さは文字数（コードポイント）で数える。
 */
@DomainRule
public final class ManualEntryRule {

    /** 内容の文の上限の文字数（採用値の値の要約と同じ）。 */
    public static final int VALUE_MAX_LENGTH = 4000;

    /** 出典の参照の上限の文字数。 */
    public static final int SOURCE_REF_MAX_LENGTH = 200;

    private ManualEntryRule() {}

    /**
     * 受け付けない理由を返す。確かめる順は、対象のキー → 内容 → 出典。
     *
     * @param targetType 対象の種類
     * @param targetKey 対象のキー
     * @param valueSummary 内容の文
     * @param sourceRef 出典の参照
     * @return 受け付けないときは理由、受け付けるときは空
     */
    public static Optional<ManualEntryRefusal> refusalOf(
            ManualEntryTargetType targetType, String targetKey, String valueSummary, String sourceRef) {
        Objects.requireNonNull(targetType, "targetType");
        if (!validKey(targetType, targetKey)) {
            return Optional.of(ManualEntryRefusal.TARGET_KEY_FORMAT);
        }
        if (blank(valueSummary)) {
            return Optional.of(ManualEntryRefusal.VALUE_BLANK);
        }
        if (length(valueSummary) > VALUE_MAX_LENGTH) {
            return Optional.of(ManualEntryRefusal.VALUE_TOO_LONG);
        }
        if (blank(sourceRef)) {
            return Optional.of(ManualEntryRefusal.SOURCE_REF_BLANK);
        }
        if (length(sourceRef) > SOURCE_REF_MAX_LENGTH) {
            return Optional.of(ManualEntryRefusal.SOURCE_REF_TOO_LONG);
        }
        return Optional.empty();
    }

    private static boolean validKey(ManualEntryTargetType targetType, String key) {
        if (blank(key)) {
            return false;
        }
        if (targetType == ManualEntryTargetType.VOYAGE) {
            return length(key) <= VoyageValues.VOYAGE_NUMBER_MAX_LENGTH;
        }
        try {
            new TrackingNumberValue(key);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    private static int length(String text) {
        return text.codePointCount(0, text.length());
    }
}
