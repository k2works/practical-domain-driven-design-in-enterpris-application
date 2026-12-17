package com.example.cargotracker.quotation.application.internal.queryservices;

import com.example.cargotracker.quotation.domain.model.aggregates.RequiredDocumentStorage;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentScanStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.RequiredDocument;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 必要書類を開く手順の共通部分（荷主・営業の問い合わせサービスで同じ制御を通す。ADR-022）。
 * 検査済みでない書類は、中身を保存先から読まずに状態だけを返す。
 */
final class DocumentOpenings {

    private DocumentOpenings() {}

    static DocumentOpening open(RequiredDocumentStorage storage, RequiredDocument document) {
        DocumentScanStatus status = storage.scanStatus(document.objectKey());
        if (!status.openable()) {
            return new DocumentOpening.Unavailable(document, status);
        }
        return new DocumentOpening.Opened(new DocumentFile(document, storage.read(document.objectKey())));
    }

    static Map<Integer, DocumentScanStatus> scanStatuses(RequiredDocumentStorage storage, TransportRequest request) {
        Map<Integer, DocumentScanStatus> statuses = new LinkedHashMap<>();
        request.currentVersion()
                .terms()
                .documents()
                .forEach(document -> statuses.put(document.documentNo(), storage.scanStatus(document.objectKey())));
        return statuses;
    }
}
