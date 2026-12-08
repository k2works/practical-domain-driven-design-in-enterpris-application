package com.example.cargotracker.identity.domain.model.aggregates;

import com.example.cargotracker.identity.domain.model.valueobjects.AuditSearchCriteria;
import java.util.List;

/**
 * 監査証跡の照会（送信ポート。US-17。Bolt 68-3 で追記のリポジトリから分けた）。書き込みは {@link AuditRecordRepository} が持つ。
 */
public interface AuditRecordSearch {

    /**
     * 条件に合う監査記録を、発生時刻の古い順（同じ時刻は ID の順）に、先頭から {@code offset} 件を飛ばして上限まで返す。
     */
    List<AuditRecord> search(AuditSearchCriteria criteria, int offset, int limit);
}
