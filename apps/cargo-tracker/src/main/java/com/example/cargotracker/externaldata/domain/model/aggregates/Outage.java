package com.example.cargotracker.externaldata.domain.model.aggregates;

import com.example.cargotracker.shared.annotation.ddd.Entity;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 停止期間。情報源ごとの外部連携の停止の開始と復旧を、記録した人と時刻とともに持つ（Bolt 77、US-15 AC1、BR-08）。復旧の時刻がない間は続いている。
 * 外部データはトランザクションスクリプト（ADR-002）で、リポジトリのポートが受け渡す record として持つ。同じ情報源の続いている停止は 1 件まで。
 *
 * @param id 停止期間 ID
 * @param dataSourceId 情報源 ID
 * @param startedAt 開始の時刻
 * @param startedBy 開始を記録したデータ責任者（利用者 ID）
 * @param endedAt 復旧の時刻（続いている間は null）
 * @param endedBy 復旧を記録したデータ責任者（続いている間は null）
 */
@Entity
public record Outage(UUID id, UUID dataSourceId, Instant startedAt, UUID startedBy, Instant endedAt, UUID endedBy) {

    public Outage {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(dataSourceId, "dataSourceId");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(startedBy, "startedBy");
        if ((endedAt == null) != (endedBy == null)) {
            throw new IllegalArgumentException("復旧の時刻と記録した人は一緒に持ちます");
        }
        if (endedAt != null && !endedAt.isAfter(startedAt)) {
            throw new IllegalArgumentException("復旧の時刻は開始より後です");
        }
    }

    /** 続いている停止を始める。 */
    public static Outage start(UUID id, UUID dataSourceId, Instant startedAt, UUID startedBy) {
        return new Outage(id, dataSourceId, startedAt, startedBy, null, null);
    }

    /** 停止が続いているか（復旧を記録していない）。 */
    public boolean open() {
        return endedAt == null;
    }

    /** 復旧を記録した停止を返す。復旧の時刻は開始より後でなければならない。 */
    public Outage end(UUID endedBy, Instant endedAt) {
        if (!open()) {
            throw new IllegalStateException("この停止はもう終わっています: " + id);
        }
        return new Outage(id, dataSourceId, startedAt, startedBy, endedAt, endedBy);
    }
}
