package com.example.cargotracker.externaldata.domain.model.aggregates;

import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.shared.annotation.ddd.Entity;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 手動情報。連携停止中に出典・入力者・入力時刻・仮状態を伴って入力した情報（Bolt 77、US-15 AC1、BR-08、ED-INV-04）。常に仮の状態で残り、修正も削除もしない。
 * 追跡や経路の値は変えない。復旧の後に、受信した原本と人が照合する（Bolt 78・79）。
 *
 * @param id 手動情報 ID
 * @param dataSourceId 情報源 ID
 * @param outageId 停止期間 ID（登録できるのは続いている停止だけ）
 * @param sourceRef 出典の参照（例: 電話の相手と日時。必須）
 * @param enteredBy 入力したデータ責任者（利用者 ID）
 * @param enteredAt 入力の時刻
 * @param provisional 仮の状態（登録の時は常に true）
 * @param targetType 対象の種類
 * @param targetKey 対象のキー（航海番号か追跡番号）
 * @param valueSummary 内容の文
 */
@Entity
public record ManualEntry(
        UUID id,
        UUID dataSourceId,
        UUID outageId,
        String sourceRef,
        UUID enteredBy,
        Instant enteredAt,
        boolean provisional,
        ManualEntryTargetType targetType,
        String targetKey,
        String valueSummary) {

    public ManualEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(dataSourceId, "dataSourceId");
        Objects.requireNonNull(outageId, "outageId");
        Objects.requireNonNull(sourceRef, "sourceRef");
        Objects.requireNonNull(enteredBy, "enteredBy");
        Objects.requireNonNull(enteredAt, "enteredAt");
        Objects.requireNonNull(targetType, "targetType");
        Objects.requireNonNull(targetKey, "targetKey");
        Objects.requireNonNull(valueSummary, "valueSummary");
    }

    /** 登録する手動情報を作る。状態は常に仮。 */
    public static ManualEntry register(
            UUID id,
            Outage outage,
            String sourceRef,
            UUID enteredBy,
            Instant enteredAt,
            ManualEntryTargetType targetType,
            String targetKey,
            String valueSummary) {
        return new ManualEntry(
                id,
                outage.dataSourceId(),
                outage.id(),
                sourceRef,
                enteredBy,
                enteredAt,
                true,
                targetType,
                targetKey,
                valueSummary);
    }
}
