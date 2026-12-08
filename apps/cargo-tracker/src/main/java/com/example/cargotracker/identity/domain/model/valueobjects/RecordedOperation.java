package com.example.cargotracker.identity.domain.model.valueobjects;

/** 監査記録に残っている操作の見分け（操作、対象の番号、版）。欠落の突き合わせに使う（US-17 AC3）。 */
public record RecordedOperation(String action, String targetId, String targetVersion) {}
