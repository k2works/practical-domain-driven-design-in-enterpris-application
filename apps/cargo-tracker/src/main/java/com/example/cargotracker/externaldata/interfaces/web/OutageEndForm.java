package com.example.cargotracker.externaldata.interfaces.web;

/** S-18 の復旧の入力（復旧の時刻）。文字列のまま受け取り、時刻の形式は画面の層が確かめる（Bolt 77）。 */
public class OutageEndForm {

    private String endedAt;

    public String getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(String endedAt) {
        this.endedAt = endedAt;
    }
}
