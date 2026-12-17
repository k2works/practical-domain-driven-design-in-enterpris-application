package com.example.cargotracker.externaldata.application.internal.queryservices;

import java.util.UUID;

/**
 * 停止を記録できる情報源。S-18 の開始の記録の選択肢で、承認済みか停止中の情報源（Bolt 77、CP-77-2）。
 *
 * @param id 情報源 ID
 * @param provider 提供元
 * @param recordType 原本種別（{@code VOYAGE}・{@code MILESTONE}）
 */
public record StartableSource(UUID id, String provider, String recordType) {}
