package com.example.cargotracker.shared.domain;

/**
 * 監査記録に残す業務の重要操作（US-17 AC1、ADR-028）。名前は監査記録の {@code action} に書き、対象の種類は {@code target_type} に書く。
 * 操作を足すときは、アクセス・監査（identity）の操作の値と画面の名前を合わせて足す。
 */
public enum BusinessOperation {
    /** 見積依頼の審査の承認（版は審査した版番号）。 */
    TRANSPORT_REQUEST_APPROVED(ScopedResourceKind.TRANSPORT_REQUEST),
    /** 見積依頼の差戻し（版は審査した版番号）。 */
    TRANSPORT_REQUEST_SENT_BACK(ScopedResourceKind.TRANSPORT_REQUEST),
    /** 見積りの提示（ID は {@code 業務番号/見積り番号}、版は見積り番号）。 */
    QUOTATION_PRESENTED(ScopedResourceKind.QUOTATION);

    private final ScopedResourceKind targetKind;

    BusinessOperation(ScopedResourceKind targetKind) {
        this.targetKind = targetKind;
    }

    public ScopedResourceKind targetKind() {
        return targetKind;
    }
}
