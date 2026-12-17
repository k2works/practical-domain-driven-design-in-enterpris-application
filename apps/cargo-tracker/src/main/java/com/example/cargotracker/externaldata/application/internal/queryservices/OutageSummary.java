package com.example.cargotracker.externaldata.application.internal.queryservices;

import java.time.Instant;
import java.util.UUID;

/**
 * 停止の一覧の 1 行。S-18 の一覧に、情報源と開始・復旧の時刻を示す（Bolt 77）。
 *
 * @param id 停止期間 ID
 * @param provider 提供元
 * @param recordType 原本種別
 * @param startedAt 開始の時刻
 * @param endedAt 復旧の時刻（続いている間は null）
 */
public record OutageSummary(UUID id, String provider, String recordType, Instant startedAt, Instant endedAt) {

    /** 停止が続いているか。 */
    public boolean open() {
        return endedAt == null;
    }
}
