package com.example.cargotracker.quotation.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;

/**
 * 書類の検査の状態。必要書類は、保存のあと非同期にウイルスの検査を受ける（ADR-022、H-11）。開けるのは検査済みだけ。
 * 状態は書類の一覧を出すたび、書類を開くたびに保存先（本番は S3 のオブジェクトのタグ）から読み、DB には持たない（Bolt 60 の CP-60-1）。
 */
@ValueObject
public enum DocumentScanStatus {
    /** 検査中。保存の直後と、検査の結果のタグがまだ付いていない間。 */
    PENDING("検査中", "検査が終わるまで、書類は開けません。しばらくしてからもう一度ご確認ください。"),
    /** 検査済み。脅威は見つからなかった。 */
    CLEAN("検査済み", ""),
    /** 拒否。脅威が見つかった。 */
    INFECTED("拒否", "この書類は安全が確認できないため、開けません。"),
    /** 検査できない。パスワード付きの圧縮・上限超過・検査の失敗など。 */
    UNSCANNABLE("検査できません", "この書類は検査できませんでした。開けません。書類を差し替えるか、担当者へ連絡してください。");

    private final String label;
    private final String guidance;

    DocumentScanStatus(String label, String guidance) {
        this.label = label;
        this.guidance = guidance;
    }

    /** 画面に出す状態名。 */
    public String label() {
        return label;
    }

    /** 開けないときの案内（開けるときは空）。 */
    public String guidance() {
        return guidance;
    }

    /** 書類を開けるか。検査済みだけ。 */
    public boolean openable() {
        return this == CLEAN;
    }
}
