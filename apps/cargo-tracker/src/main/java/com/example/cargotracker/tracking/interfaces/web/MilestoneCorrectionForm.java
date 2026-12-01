package com.example.cargotracker.tracking.interfaces.web;

/**
 * S-13 主要実績の訂正の入力（Bolt 73）。登録の入力（{@link MilestoneForm}）と同じく文字列のまま受け取り、形式の変換は
 * {@link MilestoneCorrectionFormConverter}、業務の規則はドメインに任せる。確認の画面は同じ項目を隠し項目で送り直す。
 */
public class MilestoneCorrectionForm extends MilestoneValueForm {

    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
