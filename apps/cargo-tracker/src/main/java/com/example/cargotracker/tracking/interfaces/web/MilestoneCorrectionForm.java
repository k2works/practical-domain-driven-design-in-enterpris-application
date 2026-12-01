package com.example.cargotracker.tracking.interfaces.web;

/**
 * S-13 主要実績の訂正の入力（Bolt 73）。登録の入力（{@link MilestoneForm}）と同じく文字列のまま受け取り、形式の変換は
 * {@link MilestoneCorrectionFormConverter}、業務の規則はドメインに任せる。確認の画面は同じ項目を隠し項目で送り直す。
 */
public class MilestoneCorrectionForm {

    private String kind;
    private String location;
    private String occurredAt;
    private String reason;
    private long expectedVersion;

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(String occurredAt) {
        this.occurredAt = occurredAt;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    /** 画面を開いたときの追跡記録の版（隠し項目。違えば競合）。 */
    public long getExpectedVersion() {
        return expectedVersion;
    }

    public void setExpectedVersion(long expectedVersion) {
        this.expectedVersion = expectedVersion;
    }
}
