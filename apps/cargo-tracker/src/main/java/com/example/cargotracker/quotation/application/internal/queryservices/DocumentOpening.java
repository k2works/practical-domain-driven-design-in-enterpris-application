package com.example.cargotracker.quotation.application.internal.queryservices;

import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentScanStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.RequiredDocument;

/**
 * 必要書類を開く結果（ADR-022）。検査済みなら中身を渡し、そうでなければ中身を読まずに状態だけを返す。
 * 書類がない・見えない範囲のときは、この型でなく空で返す（Q-INV-08）。
 */
public sealed interface DocumentOpening {

    /**
     * 開けた書類。
     *
     * @param file 書類の記録と中身
     */
    record Opened(DocumentFile file) implements DocumentOpening {}

    /**
     * 開けない書類（検査中・拒否・検査できない）。
     *
     * @param document 書類の記録
     * @param status 検査の状態（検査済み以外）
     */
    record Unavailable(RequiredDocument document, DocumentScanStatus status) implements DocumentOpening {

        public Unavailable {
            if (status.openable()) {
                throw new IllegalArgumentException("検査済みの書類は開ける: " + status);
            }
        }
    }
}
