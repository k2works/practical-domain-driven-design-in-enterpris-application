package com.example.cargotracker.tracking.interfaces.web;

/**
 * S-13 の主要実績の値の入力（種類・場所・発生時刻と、画面を開いた版）。下書きの修正（Bolt 75）はこの項目だけで、訂正の入力
 * （{@link MilestoneCorrectionForm}）は理由を足す。文字列のまま受け取り、形式の変換は {@link MilestoneCorrectionFormConverter} が行う。
 */
public class MilestoneValueForm {

    private String kind;
    private String location;
    private String occurredAt;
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

    /** 画面を開いたときの追跡記録の版（隠し項目。違えば競合）。 */
    public long getExpectedVersion() {
        return expectedVersion;
    }

    public void setExpectedVersion(long expectedVersion) {
        this.expectedVersion = expectedVersion;
    }
}
