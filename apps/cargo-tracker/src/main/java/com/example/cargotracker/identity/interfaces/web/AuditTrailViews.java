package com.example.cargotracker.identity.interfaces.web;

import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailEntry;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailProblem;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQueryService;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditInspection;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditResult;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditTarget;
import com.example.cargotracker.platform.web.DateTimeDisplay;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** S-21 の表示の値（Bolt 68）。 */
final class AuditTrailViews {

    private static final String NONE = "なし";

    /** 対象の種類の値と表示名（画面の選択肢の順）。 */
    private static final Map<String, String> TARGET_TYPES = targetTypeNames();

    /** 操作の表示名。すべての操作に名前があることは画面のテストが確かめる。 */
    private static final Map<AuditAction, String> ACTION_NAMES = Map.ofEntries(
            Map.entry(AuditAction.PASSWORD_VERIFIED, "password の確認"),
            Map.entry(AuditAction.LOGIN_SUCCEEDED, "ログインの成功"),
            Map.entry(AuditAction.LOGIN_FAILED, "ログインの失敗"),
            Map.entry(AuditAction.TOTP_ENROLLED, "認証アプリの登録"),
            Map.entry(AuditAction.TOTP_RE_ENROLLED, "認証アプリの再登録"),
            Map.entry(AuditAction.TOTP_RESET_BY_ADMIN, "管理者による認証アプリの登録の解除"),
            Map.entry(AuditAction.RECOVERY_CODE_USED, "回復コードの使用"),
            Map.entry(AuditAction.ACCOUNT_LOCKED, "ロック"),
            Map.entry(AuditAction.ACCOUNT_UNLOCKED, "ロックの解除"),
            Map.entry(AuditAction.SESSION_REVOKED, "session の取消し"),
            Map.entry(AuditAction.LOGOUT, "ログアウト"),
            Map.entry(AuditAction.PASSWORD_RESET_REQUESTED, "password の再設定の依頼"),
            Map.entry(AuditAction.PASSWORD_RESET_COMPLETED, "password の再設定の完了"),
            Map.entry(AuditAction.INITIAL_PASSWORD_SET, "初回の password の設定"),
            Map.entry(AuditAction.ROLES_CHANGED, "役割の変更"),
            Map.entry(AuditAction.ADMIN_SCOPE_DENIED, "管理範囲の外の試行"),
            Map.entry(AuditAction.ASSIGNED_SCOPE_DENIED, "担当範囲の外の試行"),
            Map.entry(AuditAction.ACCESS_GRANT_INVITED, "荷受人の招待"),
            Map.entry(AuditAction.ACCESS_GRANT_ACCEPTED, "荷受人の招待の受諾"),
            Map.entry(AuditAction.ACCESS_GRANT_REVOKED, "荷受人の招待の取消し"),
            Map.entry(AuditAction.TRANSPORT_REQUEST_APPROVED, "見積依頼の承認"),
            Map.entry(AuditAction.TRANSPORT_REQUEST_SENT_BACK, "見積依頼の差戻し"),
            Map.entry(AuditAction.QUOTATION_PRESENTED, "見積りの提示"),
            Map.entry(AuditAction.TRANSPORT_REQUEST_REVISED, "見積依頼の条件の変更"),
            Map.entry(AuditAction.TRANSPORT_REQUEST_WITHDRAWN, "見積依頼の取下げ"),
            Map.entry(AuditAction.QUOTATION_APPROVED, "見積りと経路の承認"),
            Map.entry(AuditAction.QUOTATION_DECLINED, "見積りの辞退"),
            Map.entry(AuditAction.ROUTE_CONFIRMED, "経路の確定"),
            Map.entry(AuditAction.BOOKING_CONFIRMED, "本予約の確定"),
            Map.entry(AuditAction.BOOKING_CHANGE_REQUESTED, "予約の変更の申請"),
            Map.entry(AuditAction.BOOKING_CANCELLATION_REQUESTED, "予約の取消しの申請"),
            Map.entry(AuditAction.BOOKING_CHANGE_APPROVED, "予約の変更の承認"),
            Map.entry(AuditAction.BOOKING_CHANGE_REJECTED, "予約の変更の却下"),
            Map.entry(AuditAction.BOOKING_CANCELLATION_APPROVED, "予約の取消しの承認"),
            Map.entry(AuditAction.BOOKING_CANCELLATION_REJECTED, "予約の取消しの却下"),
            Map.entry(AuditAction.BOOKING_AMENDMENT_CONFIRMED, "予約の変更の確定"),
            Map.entry(AuditAction.BOOKING_AMENDMENT_CANCELLED, "予約の変更の取りやめ"),
            Map.entry(AuditAction.MILESTONE_REGISTERED, "追跡の実績の登録"),
            Map.entry(AuditAction.MILESTONE_ADOPTED, "追跡の実績の採用"),
            Map.entry(AuditAction.CORRECTION_REGISTERED, "訂正の登録"),
            Map.entry(AuditAction.CORRECTION_APPROVED, "訂正の承認"),
            Map.entry(AuditAction.CORRECTION_DISMISSED, "訂正の却下"),
            Map.entry(AuditAction.USER_REGISTERED, "利用者の登録"),
            Map.entry(AuditAction.USER_SUSPENDED, "利用の停止"),
            Map.entry(AuditAction.USER_REACTIVATED, "利用の再開"),
            Map.entry(AuditAction.ASSIGNMENTS_CHANGED, "担当範囲の変更"),
            Map.entry(AuditAction.EXTERNAL_RECORD_ADOPTED, "外部原本の採用"),
            Map.entry(AuditAction.EXTERNAL_RECORD_QUARANTINED, "外部原本の隔離"),
            Map.entry(AuditAction.EXTERNAL_RECORD_DISCREPANCY_FOUND, "外部原本の差異の検出"),
            Map.entry(AuditAction.EXTERNAL_RECORD_DECIDED, "受信記録の判断"),
            Map.entry(AuditAction.DATA_SOURCE_RESUMED, "情報源の再開"),
            Map.entry(AuditAction.AUDIT_ACCESS_DENIED, "権限のない監査証跡の照会"));

    private AuditTrailViews() {}

    /** 欠落の点検の表示（US-17 AC3）。 */
    static Inspection inspection(AuditInspection inspection) {
        return new Inspection(
                inspection.applicable(),
                inspection.total(),
                inspection.total() - inspection.gaps().size(),
                DateTimeDisplay.staff(inspection.since().instant()),
                TARGET_TYPES.entrySet().stream()
                        .filter(type -> inspection.targetTypes().contains(type.getKey()))
                        .map(Map.Entry::getValue)
                        .collect(Collectors.joining("・")),
                inspection.gaps().stream()
                        .map(gap -> {
                            AuditAction action =
                                    AuditAction.valueOf(gap.operation().name());
                            String type = gap.operation().targetKind().name();
                            return new Gap(
                                    DateTimeDisplay.staff(gap.occurredAt().instant()),
                                    ACTION_NAMES.get(action),
                                    TARGET_TYPES.get(type) + " " + gap.targetId() + "（"
                                            + AuditValueNames.versionLabel(action) + " " + gap.targetVersion() + "）");
                        })
                        .toList());
    }

    record Inspection(boolean applicable, int total, int rest, String since, String targets, List<Gap> gaps) {}

    record Gap(String occurredAt, String action, String target) {}

    /**
     * 監査証跡の表の 1 行。
     *
     * @param occurredAt 時刻
     * @param action 操作の名前
     * @param actor 主体（表示名と企業名。いなければ「なし」）
     * @param target 対象（種類・ID・版。なければ「なし」）
     * @param result 結果
     * @param reason 理由（記録の値。なければ空）
     * @param before 変更前（なければ null）
     * @param after 変更後（なければ null）
     */
    record Row(
            String occurredAt,
            String action,
            String actor,
            String target,
            String result,
            String reason,
            String before,
            String after) {}

    static List<Row> rows(List<AuditTrailEntry> entries) {
        return entries.stream().map(AuditTrailViews::row).toList();
    }

    static Map<String, String> targetTypes() {
        return TARGET_TYPES;
    }

    /** 期間の上限の文言（入力欄の説明に使う。上限の値は照会のサービスの定数）。 */
    static String periodLimit() {
        return "開始日を含めて " + AuditTrailQueryService.MAX_DAYS + " 日まで。対象の種類と ID を指定したときは "
                + AuditTrailQueryService.MAX_DAYS_FOR_TARGET + " 日まで";
    }

    static String message(AuditTrailProblem problem) {
        return switch (problem) {
            case PERIOD_REVERSED -> "終了日は開始日以後にしてください";
            case PERIOD_TOO_LONG ->
                "期間は開始日を含めて " + AuditTrailQueryService.MAX_DAYS + " 日までにしてください（対象の種類と ID を指定したときは "
                        + AuditTrailQueryService.MAX_DAYS_FOR_TARGET + " 日まで）";
            case TARGET_TYPE_REQUIRED -> "対象の ID を指定するときは、対象の種類を選んでください";
            case PAGE_OUT_OF_RANGE -> "ページは 1 以上の数で指定してください";
        };
    }

    private static Row row(AuditTrailEntry entry) {
        AuditRecord auditRecord = entry.auditRecord();
        Optional<AuditTarget> target = Optional.ofNullable(auditRecord.target());
        return new Row(
                DateTimeDisplay.staff(auditRecord.occurredAt().instant()),
                ACTION_NAMES.getOrDefault(
                        auditRecord.action(), auditRecord.action().name()),
                actor(entry),
                target.map(each -> target(entry, each)).orElse(NONE),
                auditRecord.result() == AuditResult.SUCCESS ? "成功" : "失敗",
                Optional.ofNullable(auditRecord.reason())
                        .map(AuditValueNames::reason)
                        .orElse(""),
                target.map(AuditTarget::beforeState)
                        .map(value -> state(entry, value))
                        .orElse(null),
                target.map(AuditTarget::afterState)
                        .map(value -> state(entry, value))
                        .orElse(null));
    }

    private static String actor(AuditTrailEntry entry) {
        if (entry.auditRecord().actorUserId() == null) {
            return NONE;
        }
        // 利用者の行がなければ、利用者の ID を示す（主体がいた事実を落とさない）
        String name = entry.actorName()
                .orElseGet(() -> "利用者 " + entry.auditRecord().actorUserId().value());
        return entry.companyName().map(company -> name + "（" + company + "）").orElse(name);
    }

    private static String state(AuditTrailEntry entry, String value) {
        AuditRecord auditRecord = entry.auditRecord();
        return AuditValueNames.state(
                auditRecord.action(), auditRecord.target().type(), value, entry.referencedCompanies());
    }

    private static String target(AuditTrailEntry entry, AuditTarget target) {
        // 利用者と企業は名前を添え、絞り込みに使えるよう ID も残す
        String subject = entry.targetName()
                .map(name -> name + "（ID " + target.id() + "）")
                .orElse(target.id());
        String text = TARGET_TYPES.getOrDefault(target.type(), target.type()) + " " + subject;
        if (target.version() == null) {
            return text;
        }
        return text + "（" + AuditValueNames.versionLabel(entry.auditRecord().action()) + " " + target.version() + "）";
    }

    private static Map<String, String> targetTypeNames() {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("USER", "利用者");
        names.put("COMPANY", "企業");
        names.put("TRANSPORT_REQUEST", "見積依頼");
        names.put("QUOTATION", "見積り");
        names.put("ROUTING_CASE", "経路設計案件");
        names.put("BOOKING", "予約");
        names.put("TRACKING_RECORD", "追跡記録");
        names.put("SERVICE_CASE", "有人案件");
        names.put("ACCESS_GRANT", "参照許可");
        names.put("RECEIVED_RECORD", "受信記録");
        names.put("DATA_SOURCE", "情報源");
        names.put("AUDIT_TRAIL", "監査証跡");
        return java.util.Collections.unmodifiableMap(names);
    }
}
