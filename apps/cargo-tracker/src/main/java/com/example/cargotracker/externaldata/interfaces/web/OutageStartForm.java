package com.example.cargotracker.externaldata.interfaces.web;

/** S-18 の停止の開始の入力（情報源と開始の時刻）。文字列のまま受け取り、時刻の形式は画面の層が確かめる（Bolt 77）。 */
public class OutageStartForm {

    private String dataSourceId;
    private String startedAt;

    public String getDataSourceId() {
        return dataSourceId;
    }

    public void setDataSourceId(String dataSourceId) {
        this.dataSourceId = dataSourceId;
    }

    public String getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(String startedAt) {
        this.startedAt = startedAt;
    }
}
