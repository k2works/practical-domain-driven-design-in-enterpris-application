package com.example.cargotracker.externaldata.interfaces.web;

/** S-18 の手動情報の入力（対象の種類・対象のキー・内容の文・出典の参照）。文字列のまま受け取り、入力の規則はサービスが確かめる（Bolt 77）。 */
public class ManualEntryForm {

    private String targetType;
    private String targetKey;
    private String valueSummary;
    private String sourceRef;

    public String getTargetType() {
        return targetType;
    }

    public void setTargetType(String targetType) {
        this.targetType = targetType;
    }

    public String getTargetKey() {
        return targetKey;
    }

    public void setTargetKey(String targetKey) {
        this.targetKey = targetKey;
    }

    public String getValueSummary() {
        return valueSummary;
    }

    public void setValueSummary(String valueSummary) {
        this.valueSummary = valueSummary;
    }

    public String getSourceRef() {
        return sourceRef;
    }

    public void setSourceRef(String sourceRef) {
        this.sourceRef = sourceRef;
    }
}
