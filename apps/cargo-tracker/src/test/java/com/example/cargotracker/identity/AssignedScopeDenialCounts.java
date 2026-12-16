package com.example.cargotracker.identity;

import com.example.cargotracker.shared.domain.UserId;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 担当範囲の外の拒否の記録（{@code ASSIGNED_SCOPE_DENIED}）の件数を数える補助。予約・見積り・経路設計・追跡の統合テストが写していた
 * 同じ SQL を 1 か所にした（W6 レビュー M-10。Bolt 105）。
 */
public final class AssignedScopeDenialCounts {

    private AssignedScopeDenialCounts() {}

    /** 操作者の、ある種類の対象への拒否の記録の件数。 */
    public static int of(JdbcTemplate jdbc, String targetType, String targetId, UserId actor) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM identity.audit_record WHERE action = 'ASSIGNED_SCOPE_DENIED'"
                        + " AND target_type = ? AND target_id = ? AND actor_user_id = ?",
                Integer.class,
                targetType,
                targetId,
                actor.value());
    }

    /** 操作者の、対象の種類を問わない拒否の記録の件数（対象の種類を見ないテスト用。確かめる範囲を変えずに寄せる）。 */
    public static int ofAnyType(JdbcTemplate jdbc, String targetId, UserId actor) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM identity.audit_record WHERE action = 'ASSIGNED_SCOPE_DENIED' AND target_id = ?"
                        + " AND actor_user_id = ?",
                Integer.class,
                targetId,
                actor.value());
    }
}
