package com.example.cargotracker.identity.domain.model.aggregates;

import com.example.cargotracker.identity.domain.model.valueobjects.AuditSearchCriteria;
import com.example.cargotracker.identity.domain.model.valueobjects.RecordedOperation;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.List;
import java.util.Set;

/**
 * 監査証跡の照会（送信ポート。US-17。Bolt 68-3 で追記のリポジトリから分けた）。書き込みは {@link AuditRecordRepository} が持つ。
 */
public interface AuditRecordSearch {

    /**
     * 条件に合う監査記録を、発生時刻の古い順（同じ時刻は ID の順）に、先頭から {@code offset} 件を飛ばして上限まで返す。
     */
    List<AuditRecord> search(AuditSearchCriteria criteria, int offset, int limit);

    /** 発生時刻が {@code from} 以後で {@code until} より前の、版を持つ記録の操作。欠落の突き合わせに使う。 */
    Set<RecordedOperation> recordedOperations(UtcInstant from, UtcInstant until);
}
