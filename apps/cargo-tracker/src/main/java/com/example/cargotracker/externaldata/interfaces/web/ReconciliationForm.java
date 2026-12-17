package com.example.cargotracker.externaldata.interfaces.web;

/** S-18 の復旧照合の入力（期待する件数）。文字列のまま受け取り、整数かどうかは画面の層が確かめる（Bolt 78）。 */
public class ReconciliationForm {

    private String expectedCount;

    public String getExpectedCount() {
        return expectedCount;
    }

    public void setExpectedCount(String expectedCount) {
        this.expectedCount = expectedCount;
    }
}
