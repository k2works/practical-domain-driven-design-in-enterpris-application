package com.example.cargotracker.identity.interfaces.web;

import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.shared.domain.Role;
import java.util.Arrays;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * 監査記録の値（理由・状態のコードと版の番号）の画面の名前（US-17。Bolt 68-3。M-13）。コードは「名前（コード）」の形で示し、記録の値も
 * 確かめられるようにする（CP-68-3-1）。名前の表にないコードは、コードのまま示す。状態の名前は業務の画面にそろえ、同じコードでも対象の
 * 種類で意味が違うので種類ごとに持つ。業務のコンテキストの列挙には依存しない。
 */
final class AuditValueNames {

    private static final Map<String, String> REASONS = Map.ofEntries(
            Map.entry("BAD_CREDENTIALS", "password の誤り"),
            Map.entry("UNKNOWN_USER", "登録のない利用者"),
            Map.entry("SUSPENDED", "利用停止中"),
            Map.entry("COMPANY_INACTIVE", "企業が無効"),
            Map.entry("INVALID_TOTP", "確認コードの誤り"),
            Map.entry("TOTP_REUSED", "使用済みの確認コード"),
            Map.entry("TOTP_NOT_ENROLLED", "多要素認証の未登録"),
            Map.entry("INVALID_RECOVERY_CODE", "回復コードの誤り"),
            Map.entry("LOCKED", "ロック中"),
            Map.entry("SERVICE_ERROR", "システムの障害"),
            Map.entry("USAGE_ENDED", "利用終了"),
            Map.entry("TRANSFERRED", "異動"),
            Map.entry("EMERGENCY", "緊急停止"),
            Map.entry("OUT_OF_SCOPE", "担当や管理の範囲の外"),
            Map.entry("NOT_AUDITOR", "監査担当者ではない"),
            Map.entry("IDENTITY_VERIFIED", "本人確認済み"));

    private static final Map<String, Map<String, String>> STATES = Map.of(
            "TRANSPORT_REQUEST",
            Map.of(
                    "DRAFT", "差戻し（下書き）",
                    "UNDER_REVIEW", "審査中",
                    "QUOTING", "見積り作成中",
                    "QUOTED", "見積提示済み",
                    "ROUTING", "経路設計中",
                    "AWAITING_APPROVAL", "荷主承認待ち",
                    "READY_TO_BOOK", "荷主承認済み（予約待ち）",
                    "WITHDRAWN", "辞退で終了",
                    "BOOKED", "予約確定済み"),
            "QUOTATION",
            Map.of(
                    "DRAFT", "作成中",
                    "PENDING_APPROVAL", "承認待ち",
                    "PRESENTED", "提示済み",
                    "ROUTING_REQUESTED", "詳細設計依頼済み",
                    "AWAITING_SHIPPER_APPROVAL", "荷主承認待ち",
                    "APPROVED", "荷主承認済み（予約待ち）",
                    "EXPIRED", "失効",
                    "REPLACED", "置換済み",
                    "VOIDED", "無効"),
            "ROUTING_CASE",
            Map.of(
                    "DRAFT", "候補の算出待ち",
                    "CANDIDATES_PRESENTED", "候補算出済み（確定待ち）",
                    "EXPERT_REVIEW", "専門判断待ち",
                    "CONFIRMED", "確定済み",
                    "REDESIGN_REQUIRED", "再設計要",
                    "SUPERSEDED", "旧版"),
            // 予約の状態と、予約の変更・取消しの申請の状態
            "BOOKING",
            Map.of(
                    "CONFIRMED", "確定済み",
                    "AMENDING", "変更中",
                    "CANCELLED", "取消済み",
                    "IN_TRANSIT", "輸送中",
                    "COMPLETED", "輸送完了",
                    "PENDING", "承認待ち",
                    "APPROVED", "承認",
                    "REJECTED", "却下",
                    "ESCALATED", "有人対応へ引き継ぎ"),
            // 追跡の実績の状態と、訂正の状態
            "TRACKING_RECORD",
            Map.of(
                    "DRAFT", "下書き",
                    "ADOPTED", "採用",
                    "UNDER_REVIEW", "確認中",
                    "RETAINED_ONLY", "保持のみ",
                    "PENDING_APPROVAL", "承認待ち",
                    "APPLIED", "反映済み",
                    "REJECTED", "却下"),
            "ACCESS_GRANT",
            Map.of("INVITED", "招待中", "ACTIVE", "受諾済み", "REVOKED", "取消済み", "EXPIRED", "期限切れ"));

    private static final Map<String, String> USER_STATUSES = Map.of("ACTIVE", "利用中", "SUSPENDED", "利用停止");

    private static final Map<String, String> ROLES =
            Arrays.stream(Role.values()).collect(Collectors.toMap(Role::name, Role::displayName));

    private AuditValueNames() {}

    static String reason(String code) {
        return named(REASONS, code);
    }

    /**
     * 変更の前後の値。担当企業の変更は企業の名前、役割は役割の名前を並べる。名前の表がない対象の値は、そのまま返す。
     *
     * @param action 操作
     * @param targetType 対象の種類
     * @param value 記録の値
     * @param companies 値が指す企業の ID と名前
     */
    static String state(AuditAction action, String targetType, String value, Map<String, String> companies) {
        return switch (action) {
            case ASSIGNMENTS_CHANGED -> list(value, "、", id -> companies.getOrDefault(id, id));
            case ROLES_CHANGED, USER_REGISTERED -> list(value, "・", role -> named(ROLES, role));
            case USER_SUSPENDED, USER_REACTIVATED -> named(USER_STATUSES, value);
            default -> named(STATES.getOrDefault(targetType, Map.of()), value);
        };
    }

    /** 版の欄の番号の意味（CP-68-3-2）。業務の操作のうち、版でない番号を記録するものだけを言い換える。 */
    static String versionLabel(AuditAction action) {
        return switch (action) {
            case QUOTATION_PRESENTED, QUOTATION_DECLINED, BOOKING_CONFIRMED -> "見積り番号";
            case QUOTATION_APPROVED, ROUTE_CONFIRMED -> "経路版";
            case BOOKING_CHANGE_REQUESTED,
                    BOOKING_CANCELLATION_REQUESTED,
                    BOOKING_CHANGE_APPROVED,
                    BOOKING_CHANGE_REJECTED,
                    BOOKING_CANCELLATION_APPROVED,
                    BOOKING_CANCELLATION_REJECTED -> "申請";
            case BOOKING_AMENDMENT_CONFIRMED, BOOKING_AMENDMENT_CANCELLED -> "予約版";
            case MILESTONE_REGISTERED, MILESTONE_ADOPTED -> "実績";
            case CORRECTION_REGISTERED, CORRECTION_APPROVED, CORRECTION_DISMISSED -> "訂正";
            default -> "版";
        };
    }

    private static String list(String value, String separator, UnaryOperator<String> name) {
        if (value.isEmpty()) {
            return "なし";
        }
        return Arrays.stream(value.split(",")).map(name).collect(Collectors.joining(separator));
    }

    private static String named(Map<String, String> names, String code) {
        String name = names.get(code);
        return name == null ? code : name + "（" + code + "）";
    }
}
