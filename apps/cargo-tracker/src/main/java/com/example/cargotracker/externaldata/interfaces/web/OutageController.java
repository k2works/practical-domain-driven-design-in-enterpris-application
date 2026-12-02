package com.example.cargotracker.externaldata.interfaces.web;

import com.example.cargotracker.externaldata.application.internal.commands.CompleteReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commands.EndOutageCommand;
import com.example.cargotracker.externaldata.application.internal.commands.RegisterManualEntryCommand;
import com.example.cargotracker.externaldata.application.internal.commands.ResolveDiscrepancyCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartOutageCommand;
import com.example.cargotracker.externaldata.application.internal.commands.StartReconciliationCommand;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageOutcome.Refusal;
import com.example.cargotracker.externaldata.application.internal.commandservices.OutageService;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationOutcome;
import com.example.cargotracker.externaldata.application.internal.commandservices.ReconciliationService;
import com.example.cargotracker.externaldata.application.internal.queryservices.OutageDetail;
import com.example.cargotracker.externaldata.application.internal.queryservices.OutageQueryService;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryRefusal;
import com.example.cargotracker.externaldata.domain.model.valueobjects.ManualEntryTargetType;
import com.example.cargotracker.platform.web.DateTimeDisplay;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * S-18 連携停止と手動情報（データ責任者。US-15 AC1。Bolt 77、CP-77-4）。一覧で停止を一覧し、情報源ごとに停止の開始を記録する。詳細で手動情報の
 * 一覧と登録、復旧の記録をする。トランザクションを持たず、サービスの結果を文言と行き先に変えるだけで、停止の定めと入力の規則は持たない。
 * 記録したら PRG で詳細へ移り、知らせを示す。誤りは欄の誤り（{@code rejectValue}）だけにする（エラー要約が欄の名前を引く）。
 * 時刻は日本時間の「2026-12-02 10:00」の形で受け取る。入力者の名前は一覧にも詳細にも出さず、入力の時刻を示す。
 */
@Controller
@RequestMapping(OutageController.LIST_URL)
public class OutageController {

    static final String LIST_URL = "/staff/external-data/outages";

    private static final String INDEX_VIEW = "externaldata/outages/index";
    private static final String SHOW_VIEW = "externaldata/outages/show";
    private static final String START_FORM = "outageStartForm";
    private static final String ENTRY_FORM = "manualEntryForm";
    private static final String END_FORM = "outageEndForm";
    private static final String RECONCILIATION_FORM = "reconciliationForm";
    private static final String EXPECTED_COUNT = "expectedCount";
    private static final String DATA_SOURCE_ID = "dataSourceId";
    private static final String STARTED_AT = "startedAt";
    private static final String ENDED_AT = "endedAt";
    private static final String TARGET_TYPE = "targetType";
    private static final String TARGET_KEY = "targetKey";
    private static final String VALUE_SUMMARY = "valueSummary";
    private static final String SOURCE_REF = "sourceRef";

    /** エラー要約に出す項目の名前。文言は項目の名前で始めない（共通部品「エラー要約」）。 */
    private static final Map<String, String> FIELD_LABELS = Map.of(
            DATA_SOURCE_ID, "情報源",
            STARTED_AT, "開始の時刻",
            ENDED_AT, "復旧の時刻",
            TARGET_TYPE, "対象の種類",
            TARGET_KEY, "対象のキー",
            VALUE_SUMMARY, "内容",
            SOURCE_REF, "出典",
            EXPECTED_COUNT, "期待する件数");

    /** 原本種別の表示名。 */
    private static final Map<String, String> RECORD_TYPE_LABELS = Map.of("VOYAGE", "航海", "MILESTONE", "主要実績");

    private final OutageService service;
    private final ReconciliationService reconciliationService;
    private final OutageQueryService queries;

    public OutageController(
            OutageService service, ReconciliationService reconciliationService, OutageQueryService queries) {
        this.service = service;
        this.reconciliationService = reconciliationService;
        this.queries = queries;
    }

    /** 一覧と、停止の開始を記録する欄。 */
    @GetMapping
    public String index(Model model) {
        return indexView(new OutageStartForm(), model);
    }

    /** 停止の開始を記録する。記録したら詳細へ PRG で移る。 */
    @PostMapping
    public String start(
            @ModelAttribute(START_FORM) OutageStartForm form,
            BindingResult errors,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        Optional<UUID> sourceId = parse(form.getDataSourceId());
        if (blank(form.getDataSourceId())) {
            errors.rejectValue(DATA_SOURCE_ID, "dataSourceId.required", "情報源を 1 つ選んでください。");
        } else if (sourceId.isEmpty()) {
            errors.rejectValue(DATA_SOURCE_ID, "dataSourceId.notFound", "選んだ情報源が見つかりません。選び直してください。");
        }
        Optional<Instant> startedAt = OutageFormConverter.time(form.getStartedAt(), STARTED_AT, errors);
        if (errors.hasErrors()) {
            return indexView(form, model);
        }
        OutageOutcome outcome = service.start(actor, new StartOutageCommand(sourceId.get(), startedAt.get()));
        return switch (outcome) {
            case OutageOutcome.Done done -> saved(redirectAttributes, done, "停止の開始を記録しました。", Optional.empty());
            case OutageOutcome.Refused refused -> {
                errors.rejectValue(
                        refusalField(refused.reason()), "outage." + refused.reason(), refusalMessage(refused.reason()));
                yield indexView(form, model);
            }
            case OutageOutcome.NotPermitted _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            case OutageOutcome.EntryRefused _ -> throw new IllegalStateException("停止の開始が手動情報の入力を断ることはありません");
        };
    }

    /** 停止の詳細。手動情報と、続いている間は登録と復旧の欄を示す。ない停止と形の誤った ID は共通の 404。 */
    @GetMapping("/{outageId}")
    public String show(@PathVariable String outageId, Model model) {
        return showView(detailOf(outageId), new ManualEntryForm(), new OutageEndForm(), model);
    }

    /** 手動情報を登録する。登録したら詳細へ PRG で移り、仮の状態で残ることを知らせる。 */
    @PostMapping("/{outageId}/manual-entries")
    public String registerManualEntry(
            @PathVariable String outageId,
            @ModelAttribute(ENTRY_FORM) ManualEntryForm form,
            BindingResult errors,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        OutageDetail detail = detailOf(outageId);
        Optional<ManualEntryTargetType> targetType = targetType(form.getTargetType());
        if (targetType.isEmpty()) {
            errors.rejectValue(TARGET_TYPE, "targetType.required", "対象の種類を選んでください。");
            return showView(detail, form, new OutageEndForm(), model);
        }
        OutageOutcome outcome = service.registerManualEntry(
                actor,
                new RegisterManualEntryCommand(
                        detail.id(),
                        targetType.get(),
                        form.getTargetKey(),
                        form.getValueSummary(),
                        form.getSourceRef()));
        return switch (outcome) {
            case OutageOutcome.Done done ->
                saved(redirectAttributes, done, "手動情報を登録しました。仮の状態で残ります。", Optional.of(detail.id()));
            case OutageOutcome.EntryRefused refused -> {
                entryRefusal(refused.reason(), targetType.get(), errors);
                yield showView(detail, form, new OutageEndForm(), model);
            }
            case OutageOutcome.Refused refused -> {
                errors.rejectValue(VALUE_SUMMARY, "outage." + refused.reason(), "この停止にはもう登録できません。停止の一覧から開き直してください。");
                yield showView(detail, form, new OutageEndForm(), model);
            }
            case OutageOutcome.NotPermitted _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    /** 復旧を記録する。記録したら詳細へ PRG で移る。 */
    @PostMapping("/{outageId}/end")
    public String end(
            @PathVariable String outageId,
            @ModelAttribute(END_FORM) OutageEndForm form,
            BindingResult errors,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        OutageDetail detail = detailOf(outageId);
        Optional<Instant> endedAt = OutageFormConverter.time(form.getEndedAt(), ENDED_AT, errors);
        if (errors.hasErrors()) {
            return showView(detail, new ManualEntryForm(), form, model);
        }
        OutageOutcome outcome = service.end(actor, new EndOutageCommand(detail.id(), endedAt.get()));
        return switch (outcome) {
            case OutageOutcome.Done done -> saved(redirectAttributes, done, "復旧を記録しました。", Optional.of(detail.id()));
            case OutageOutcome.Refused refused -> {
                errors.rejectValue(ENDED_AT, "outage." + refused.reason(), endMessage(refused.reason()));
                yield showView(detail, new ManualEntryForm(), form, model);
            }
            case OutageOutcome.NotPermitted _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            case OutageOutcome.EntryRefused _ -> throw new IllegalStateException("復旧の記録が手動情報の入力を断ることはありません");
        };
    }

    /** 復旧照合を始める（照合中なら作り直す。Bolt 78、US-15 AC3）。始めたら詳細へ PRG で移る。 */
    @PostMapping("/{outageId}/reconciliation")
    public String startReconciliation(
            @PathVariable String outageId,
            @ModelAttribute(RECONCILIATION_FORM) ReconciliationForm form,
            BindingResult errors,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        OutageDetail detail = detailOf(outageId);
        OptionalInt expected = expectedCount(form.getExpectedCount());
        if (expected.isEmpty()) {
            errors.rejectValue(EXPECTED_COUNT, "expectedCount.invalid", "期待する件数は 0 以上の整数で入力してください。");
            return showView(detail, new ManualEntryForm(), new OutageEndForm(), form, model);
        }
        ReconciliationOutcome outcome =
                reconciliationService.start(actor, new StartReconciliationCommand(detail.id(), expected.getAsInt()));
        return switch (outcome) {
            case ReconciliationOutcome.Done _ -> {
                redirectAttributes.addFlashAttribute("result", "復旧照合を始めました。");
                yield "redirect:" + LIST_URL + "/" + detail.id();
            }
            case ReconciliationOutcome.Refused refused -> {
                errors.rejectValue(
                        EXPECTED_COUNT, "reconciliation." + refused.reason(), reconciliationMessage(refused.reason()));
                yield showView(detail, new ManualEntryForm(), new OutageEndForm(), form, model);
            }
            case ReconciliationOutcome.NotPermitted _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    /** 差異に対応を記録する（Bolt 79、US-15 AC4）。記録したら詳細へ PRG で移る。 */
    @PostMapping("/{outageId}/reconciliation/discrepancies/{discrepancyNo}/resolution")
    public String resolveDiscrepancy(
            @PathVariable String outageId,
            @PathVariable String discrepancyNo,
            @RequestParam(required = false) String resolution,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        OutageDetail detail = detailOf(outageId);
        int no = parseNumber(discrepancyNo);
        ReconciliationOutcome outcome =
                reconciliationService.resolve(actor, new ResolveDiscrepancyCommand(detail.id(), no, resolution));
        return switch (outcome) {
            case ReconciliationOutcome.Done _ -> reconciliationDone(redirectAttributes, "対応を記録しました。", detail);
            case ReconciliationOutcome.Refused refused ->
                reconciliationRefused(detail, "resolution-" + no, refused.reason(), model);
            case ReconciliationOutcome.NotPermitted _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    /** 復旧照合を完了にする（Bolt 79、US-15 AC4）。完了したら詳細へ PRG で移る。 */
    @PostMapping("/{outageId}/reconciliation/completion")
    public String completeReconciliation(
            @PathVariable String outageId,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        OutageDetail detail = detailOf(outageId);
        ReconciliationOutcome outcome =
                reconciliationService.complete(actor, new CompleteReconciliationCommand(detail.id()));
        return switch (outcome) {
            case ReconciliationOutcome.Done _ -> reconciliationDone(redirectAttributes, "復旧照合を完了しました。", detail);
            case ReconciliationOutcome.Refused refused ->
                reconciliationRefused(detail, "complete-reconciliation", refused.reason(), model);
            case ReconciliationOutcome.NotPermitted _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    private static String reconciliationDone(
            RedirectAttributes redirectAttributes, String message, OutageDetail detail) {
        redirectAttributes.addFlashAttribute("result", message);
        return "redirect:" + LIST_URL + "/" + detail.id();
    }

    /** 差異の確認と完了の断りは、エラー要約に示す（欄の誤りではないので、操作した欄へのリンクを付ける）。 */
    private String reconciliationRefused(
            OutageDetail detail, String targetId, ReconciliationOutcome.Refusal reason, Model model) {
        model.addAttribute("reconciliationError", reconciliationMessage(reason));
        model.addAttribute("reconciliationErrorTarget", targetId);
        return showView(detail, new ManualEntryForm(), new OutageEndForm(), new ReconciliationForm(), model);
    }

    /** 差異の番号は整数だけ。形の誤りは、ない画面と同じ 404。 */
    private static int parseNumber(String text) {
        try {
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException _) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private String indexView(OutageStartForm form, Model model) {
        var listing = queries.listing();
        model.addAttribute(START_FORM, form);
        model.addAttribute("sources", listing.startableSources());
        model.addAttribute("outages", listing.outages());
        model.addAttribute("fieldLabels", FIELD_LABELS);
        model.addAttribute("recordTypeLabels", RECORD_TYPE_LABELS);
        model.addAttribute("timeNote", "例: 2026-12-02 10:00。日本時間（Asia/Tokyo、UTC+09:00）で入力します。");
        model.addAttribute("shown", (java.util.function.Function<Instant, String>) DateTimeDisplay::staff);
        return INDEX_VIEW;
    }

    private String showView(OutageDetail detail, ManualEntryForm entryForm, OutageEndForm endForm, Model model) {
        return showView(detail, entryForm, endForm, new ReconciliationForm(), model);
    }

    private String showView(
            OutageDetail detail,
            ManualEntryForm entryForm,
            OutageEndForm endForm,
            ReconciliationForm reconciliationForm,
            Model model) {
        model.addAttribute("outage", detail);
        model.addAttribute(RECONCILIATION_FORM, reconciliationForm);
        model.addAttribute(ENTRY_FORM, entryForm);
        model.addAttribute(END_FORM, endForm);
        model.addAttribute("fieldLabels", FIELD_LABELS);
        model.addAttribute("recordTypeLabels", RECORD_TYPE_LABELS);
        model.addAttribute("targetTypes", ManualEntryTargetType.values());
        model.addAttribute("timeNote", "例: 2026-12-02 10:00。日本時間（Asia/Tokyo、UTC+09:00）で入力します。");
        model.addAttribute("shown", (java.util.function.Function<Instant, String>) DateTimeDisplay::staff);
        return SHOW_VIEW;
    }

    private OutageDetail detailOf(String outageId) {
        return parse(outageId)
                .flatMap(queries::detail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /** 記録できたら詳細へ PRG で移る（開始は新しい停止の詳細、手動情報と復旧は同じ停止の詳細）。 */
    private static String saved(
            RedirectAttributes redirectAttributes, OutageOutcome.Done done, String message, Optional<UUID> outageId) {
        redirectAttributes.addFlashAttribute("result", message);
        return "redirect:" + LIST_URL + "/" + outageId.orElse(done.id());
    }

    private static Optional<ManualEntryTargetType> targetType(String text) {
        if (blank(text)) {
            return Optional.empty();
        }
        try {
            return Optional.of(ManualEntryTargetType.valueOf(text));
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }

    private static Optional<UUID> parse(String text) {
        if (blank(text)) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(text.strip()));
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }

    /** 期待する件数は 0 以上の整数だけ（符号・小数・桁区切りは受け取らない）。 */
    private static OptionalInt expectedCount(String text) {
        if (blank(text) || !text.strip().matches("\\d{1,9}")) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(Integer.parseInt(text.strip()));
    }

    /** 復旧照合の断りの理由ごとの文言（理由を足したら、ここに足す。足し忘れは OutageControllerTest が検出する）。 */
    private static final Map<ReconciliationOutcome.Refusal, String> RECONCILIATION_MESSAGES = reconciliationMessages();

    private static Map<ReconciliationOutcome.Refusal, String> reconciliationMessages() {
        Map<ReconciliationOutcome.Refusal, String> messages = new EnumMap<>(ReconciliationOutcome.Refusal.class);
        messages.put(ReconciliationOutcome.Refusal.NOT_FOUND, "この停止が見つかりません。停止の一覧から開き直してください。");
        messages.put(ReconciliationOutcome.Refusal.OUTAGE_OPEN, "復旧を記録していない停止には、照合を始められません。先に復旧を記録してください。");
        messages.put(ReconciliationOutcome.Refusal.ALREADY_COMPLETED, "この停止の復旧照合はすでに完了しています。作り直せません。");
        messages.put(ReconciliationOutcome.Refusal.EXPECTED_COUNT_NEGATIVE, "期待する件数は 0 以上の整数で入力してください。");
        messages.put(ReconciliationOutcome.Refusal.CONFIRMATION_STARTED, "差異の確認が始まっているため、復旧照合を作り直せません。");
        messages.put(ReconciliationOutcome.Refusal.NOT_STARTED, "この停止の復旧照合は、まだ始めていません。先に始めてください。");
        messages.put(ReconciliationOutcome.Refusal.DISCREPANCY_NOT_FOUND, "その差異が見つかりません。復旧照合の画面から開き直してください。");
        messages.put(ReconciliationOutcome.Refusal.ALREADY_RESOLVED, "この差異には、もう対応を記録しています。");
        messages.put(ReconciliationOutcome.Refusal.RESOLUTION_BLANK, "対応の記録を入力してください（何をしたか、なぜ問題ないか）。");
        messages.put(ReconciliationOutcome.Refusal.RESOLUTION_TOO_LONG, "対応の記録は 4,000 文字までで入力してください。");
        messages.put(ReconciliationOutcome.Refusal.COUNTS_MISMATCH, "受信件数と期待する件数が一致しないため、完了できません。");
        messages.put(ReconciliationOutcome.Refusal.UNRESOLVED_DISCREPANCIES, "対応を記録していない差異があるため、完了できません。");
        return messages;
    }

    private static String reconciliationMessage(ReconciliationOutcome.Refusal reason) {
        return RECONCILIATION_MESSAGES.get(reason);
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    private static String refusalField(Refusal reason) {
        return reason == Refusal.START_IN_FUTURE ? STARTED_AT : DATA_SOURCE_ID;
    }

    private static String refusalMessage(Refusal reason) {
        return switch (reason) {
            case NOT_FOUND -> "選んだ情報源が見つかりません。選び直してください。";
            case SOURCE_NOT_ELIGIBLE -> "選んだ情報源は承認されていないため、停止を記録できません。選び直してください。";
            case ALREADY_OPEN -> "この情報源には、終わっていない停止があります。先に復旧を記録してください。";
            case START_IN_FUTURE -> "開始の時刻は今より前にしてください。";
            default -> throw new IllegalStateException("開始で起きない理由: " + reason);
        };
    }

    private static String endMessage(Refusal reason) {
        return switch (reason) {
            case END_NOT_AFTER_START -> "復旧の時刻は開始より後にしてください。";
            case END_IN_FUTURE -> "復旧の時刻は今より前にしてください。";
            case ALREADY_ENDED -> "この停止はすでに終わっています。停止の一覧から開き直してください。";
            default -> throw new IllegalStateException("復旧で起きない理由: " + reason);
        };
    }

    private static void entryRefusal(ManualEntryRefusal reason, ManualEntryTargetType type, BindingResult errors) {
        switch (reason) {
            case TARGET_KEY_FORMAT ->
                errors.rejectValue(
                        TARGET_KEY,
                        "targetKey.format",
                        type == ManualEntryTargetType.VOYAGE
                                ? "航海番号を 30 文字までで入力してください。"
                                : "追跡番号（CT で始まる 14 文字）の形で入力してください。");
            case VALUE_BLANK -> errors.rejectValue(VALUE_SUMMARY, "valueSummary.required", "内容を入力してください。");
            case VALUE_TOO_LONG ->
                errors.rejectValue(VALUE_SUMMARY, "valueSummary.tooLong", "内容は 4,000 文字までで入力してください。");
            case SOURCE_REF_BLANK -> errors.rejectValue(SOURCE_REF, "sourceRef.required", "出典を入力してください（例: 電話の相手と日時）。");
            default -> errors.rejectValue(SOURCE_REF, "sourceRef.tooLong", "出典は 200 文字までで入力してください。");
        }
    }
}
