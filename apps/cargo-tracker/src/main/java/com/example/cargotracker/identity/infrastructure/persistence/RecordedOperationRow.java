package com.example.cargotracker.identity.infrastructure.persistence;

/** 監査記録の操作と対象の番号と版の行。 */
public record RecordedOperationRow(String action, String targetId, String targetVersion) {}
