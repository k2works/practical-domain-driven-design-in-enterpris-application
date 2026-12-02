package com.example.cargotracker.externaldata.application.internal.queryservices;

import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 停止の詳細。S-18 の詳細に、停止と手動情報（入力の新しい順）を示す。入力者の名前は出さず、入力の時刻を示す（Bolt 77、CP-77-4）。
 *
 * @param id 停止期間 ID
 * @param provider 提供元
 * @param recordType 原本種別
 * @param startedAt 開始の時刻
 * @param endedAt 復旧の時刻（続いている間は null）
 * @param entries 手動情報
 * @param reconciliation 復旧照合（始めていなければ null。Bolt 78）
 */
public record OutageDetail(
        UUID id,
        String provider,
        String recordType,
        Instant startedAt,
        Instant endedAt,
        List<Entry> entries,
        ReconciliationView reconciliation) {

    public OutageDetail {
        entries = List.copyOf(entries);
    }

    /** 停止が続いているか（続いている間だけ手動情報の登録と復旧の記録ができる）。 */
    public boolean open() {
        return endedAt == null;
    }

    /**
     * 手動情報の 1 行。
     *
     * @param targetType 対象の種類
     * @param targetKey 対象のキー
     * @param valueSummary 内容の文
     * @param sourceRef 出典の参照
     * @param enteredAt 入力の時刻
     * @param provisional 仮の状態
     */
    public record Entry(
            ManualEntryTargetType targetType,
            String targetKey,
            String valueSummary,
            String sourceRef,
            Instant enteredAt,
            boolean provisional) {}
}
