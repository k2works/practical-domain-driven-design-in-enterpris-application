package com.example.cargotracker.identity.domain.model.aggregates;

import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditSearchCriteria;
import com.example.cargotracker.identity.domain.model.valueobjects.SuspensionRecord;
import com.example.cargotracker.shared.domain.UserId;
import java.util.List;
import java.util.Optional;

/**
 * 監査記録のリポジトリ（送信ポート）。追記と照会だけを持ち、更新と削除はしない（IA-INV-07）。
 */
public interface AuditRecordRepository {

    void append(AuditRecord auditRecord);

    /** 操作者の監査記録を、発生時刻の古い順に返す。 */
    List<AuditRecord> findByActorUserId(UserId actor);

    /**
     * 対象の利用者の今の停止の記録（最新の監査記録 {@code USER_SUSPENDED}）を、停止した人の今の表示名とともに返す（Bolt 38c2。S-20 の
     * 詳細）。停止の記録がなければ空。停止と再開のうち最新が再開なら空（前の停止を今の停止として返さない）。最新の停止の行に理由か操作者が
     * なければ空（DB を直接書き換えた行。前の停止には戻らない）。停止した人の利用者の行がなければ、表示名を空にして記録は返す。
     */
    Optional<SuspensionRecord> findLatestUserSuspension(UserId target);

    /**
     * 操作と対象（種類と ID）の監査記録があるか（Bolt 39b3b。イベント経由の監査の冪等。IA-INV-15）。再配信で同じ記録を重ねないために、
     * listener が追記の前に引く。前提は「（操作、対象）ごとにイベントは 1 つ」。
     */
    boolean existsByActionAndTarget(AuditAction action, String targetType, String targetId);

    /**
     * 条件に合う監査記録を、発生時刻の古い順（同じ時刻は ID の順）に上限まで返す（US-17。Bolt 68）。
     */
    List<AuditRecord> search(AuditSearchCriteria criteria, int limit);
}
