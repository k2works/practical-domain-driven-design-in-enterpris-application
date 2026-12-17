package com.example.cargotracker.tracking.interfaces.web;

import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.tracking.application.internal.commands.RegisterCorrectionCommand;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionRegistrationOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingRecordCommandService;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordQueryService;
import com.example.cargotracker.tracking.domain.model.aggregates.CorrectionRegistration;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionRejectionReason;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 主要実績の訂正の入力・確認・登録（S-13、US-13 AC1〜AC3。Bolt 73）。追跡管理者だけが使う（認可は {@code SecurityConfiguration} の
 * {@code /staff/tracking-records/**} とコマンドの役割の確かめ）。流れは 入力 → 確認（何も書かない。BR-13）→ 登録して S-12 に PRG。
 * 担当範囲の外は、入力の変換より先に試行を記録して 404 にする。
 */
@Controller
@RequestMapping("/staff/tracking-records/{trackingNumber}/milestones/{milestoneNo}/corrections")
public class MilestoneCorrectionController {

    private static final String FORM_VIEW = "tracking/staff/corrections/new";
    private static final String CONFIRM_VIEW = "tracking/staff/corrections/confirm";
    private static final String TO_DETAIL = "redirect:/staff/tracking-records/{trackingNumber}";
    private static final String RESULT = "result";
    private static final String PROBLEM = "problem";
    private static final String CONFLICT_MESSAGE = "ほかの更新が先にこの追跡記録を変更しました。最新の主要実績を確かめ、必要なら、もう一度訂正してください。";

    /** エラー要約に出す項目の名前。 */
    private static final Map<String, String> FIELD_LABELS =
            Map.of("kind", "種類", "location", "場所", "occurredAt", "発生時刻", "reason", "訂正の理由");

    private final TrackingRecordQueryService queryService;
    private final TrackingRecordCommandService commandService;
    private final TrackingOutOfScopeResponder outOfScope;

    public MilestoneCorrectionController(
            TrackingRecordQueryService queryService,
            TrackingRecordCommandService commandService,
            TrackingOutOfScopeResponder outOfScope) {
        this.queryService = queryService;
        this.commandService = commandService;
        this.outOfScope = outOfScope;
    }

    /** 訂正の入力。今の値を初期値にする。訂正できない実績は S-12 に戻して理由を示す。 */
    @GetMapping("/new")
    public String form(
            @PathVariable String trackingNumber,
            @PathVariable int milestoneNo,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        Target target = target(trackingNumber, milestoneNo, actor);
        Optional<CorrectionRejectionReason> blocker = target.trackingRecord().correctionBlocker(milestoneNo);
        if (blocker.isPresent()) {
            return blocked(milestoneNo, blocker.get(), redirectAttributes);
        }
        return formView(
                target,
                MilestoneCorrectionFormConverter.initial(
                        target.milestone(), target.trackingRecord().aggregateVersion()),
                model);
    }

    /** 確認の画面。登録と同じ判定で確かめ、今の値と訂正の値を並べる。何も書かない。 */
    @PostMapping("/confirm")
    public String confirm(
            @PathVariable String trackingNumber,
            @PathVariable int milestoneNo,
            @ModelAttribute("correctionForm") MilestoneCorrectionForm form,
            BindingResult bindingResult,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        rejectOutOfScope(trackingNumber, actor);
        Target target = target(trackingNumber, milestoneNo, actor);
        Optional<RegisterCorrectionCommand> command = MilestoneCorrectionFormConverter.convert(
                form, target.trackingRecord().trackingNumber(), target.milestone(), bindingResult);
        if (command.isEmpty()) {
            return formView(target, form, model);
        }
        CorrectionRegistrationOutcome outcome = commandService.checkCorrection(command.get(), actor);
        if (outcome instanceof CorrectionRegistrationOutcome.Acceptable) {
            model.addAttribute("trackingNumber", trackingNumber(target));
            model.addAttribute("milestoneNo", milestoneNo);
            model.addAttribute("correctionForm", form);
            model.addAttribute("current", TrackingRecordViews.correctionValue(target.milestone()));
            model.addAttribute(
                    "corrected",
                    TrackingRecordViews.correctionValue(command.get().value()));
            model.addAttribute("reason", command.get().reason());
            addImpact(target.trackingRecord(), command.get(), actor, model);
            return CONFIRM_VIEW;
        }
        return refused(outcome, target, form, bindingResult, actor, model, redirectAttributes);
    }

    /**
     * BR-13 の現在状態、影響、実行者。登録しただけでは何も変わらないので、影響は承認されて反映した場合を、登録と反映の判定を書かずに試して示す。
     */
    private static void addImpact(
            TrackingRecord current, RegisterCorrectionCommand command, AuthenticatedActor actor, Model model) {
        model.addAttribute("currentStatus", TrackingRecordViews.status(current.currentStatus()));
        model.addAttribute("executor", actor.displayName());
        CorrectionRegistration registration = current.registerCorrection(
                command.milestoneNo(),
                command.value(),
                command.reason(),
                actor.userId(),
                command.value().occurredAt());
        List<String> impact = registration instanceof CorrectionRegistration.Registered(var registered, var correction)
                ? CorrectionImpactViews.impact(current, registered.previewCorrection(correction.correctionNo()))
                : List.of();
        model.addAttribute("impact", impact);
    }

    /** 確認の画面の「入力に戻る」。入力を保持して入力の画面を示す。何も書かない。 */
    @PostMapping(params = "back")
    public String back(
            @PathVariable String trackingNumber,
            @PathVariable int milestoneNo,
            @ModelAttribute("correctionForm") MilestoneCorrectionForm form,
            AuthenticatedActor actor,
            Model model) {
        rejectOutOfScope(trackingNumber, actor);
        return formView(target(trackingNumber, milestoneNo, actor), form, model);
    }

    /** 訂正を登録する。登録したら PRG で S-12 に戻って結果を示す。 */
    @PostMapping(params = "!back")
    public String register(
            @PathVariable String trackingNumber,
            @PathVariable int milestoneNo,
            @ModelAttribute("correctionForm") MilestoneCorrectionForm form,
            BindingResult bindingResult,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        rejectOutOfScope(trackingNumber, actor);
        Target target = target(trackingNumber, milestoneNo, actor);
        Optional<RegisterCorrectionCommand> command = MilestoneCorrectionFormConverter.convert(
                form, target.trackingRecord().trackingNumber(), target.milestone(), bindingResult);
        if (command.isEmpty()) {
            return formView(target, form, model);
        }
        CorrectionRegistrationOutcome outcome = commandService.registerCorrection(command.get(), actor);
        if (outcome instanceof CorrectionRegistrationOutcome.Registered(int correctionNo, int corrected)) {
            redirectAttributes.addFlashAttribute(
                    RESULT, "実績 " + corrected + " の訂正（訂正 " + correctionNo + "）を登録しました。承認されるまで、実績と現在状態は変わりません。");
            return TO_DETAIL;
        }
        return refused(outcome, target, form, bindingResult, actor, model, redirectAttributes);
    }

    /** 登録できない結果の示し方。入力の誤りは項目の下とエラー要約、訂正できない実績と競合は S-12 の警告。 */
    private String refused(
            CorrectionRegistrationOutcome outcome,
            Target target,
            MilestoneCorrectionForm form,
            BindingResult bindingResult,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        return switch (outcome) {
            case CorrectionRegistrationOutcome.Rejected(CorrectionRejectionReason reason) -> {
                Optional<InputError> inputError = inputError(reason);
                if (inputError.isEmpty()) {
                    yield blocked(target.milestone().milestoneNo(), reason, redirectAttributes);
                }
                InputError error = inputError.get();
                bindingResult.rejectValue(error.field(), error.field() + ".rejected", error.message());
                yield formView(target, form, model);
            }
            case CorrectionRegistrationOutcome.Conflict _ -> {
                redirectAttributes.addFlashAttribute(PROBLEM, CONFLICT_MESSAGE);
                yield TO_DETAIL;
            }
            case CorrectionRegistrationOutcome.NotFound _ -> throw notFound();
            case CorrectionRegistrationOutcome.OutOfScope _ ->
                throw outOfScope.recordAndNotFound(actor, trackingNumber(target));
            // URL の規則で追跡管理者に限っているので、ここは画面を開いた後に役割が外れたときの守り
            case CorrectionRegistrationOutcome.NotPermitted _ ->
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            case CorrectionRegistrationOutcome.Registered _, CorrectionRegistrationOutcome.Acceptable _ ->
                throw new IllegalStateException("この操作で起きない結果: " + outcome);
        };
    }

    private record InputError(String field, String message) {}

    /** 入力を直せば受け付ける理由だけが項目の誤り。 */
    private static Optional<InputError> inputError(CorrectionRejectionReason reason) {
        return switch (reason) {
            case REASON_REQUIRED -> Optional.of(new InputError("reason", MilestoneFormConverter.REQUIRED_MESSAGE));
            case REASON_TOO_LONG -> Optional.of(new InputError("reason", "4000 文字までで入力してください"));
            case UNCHANGED -> Optional.of(new InputError("kind", "種類・場所・発生時刻のどれかを今の値から変えてください"));
            case OCCURRED_IN_FUTURE -> Optional.of(new InputError("occurredAt", "いまより前の日時を入力してください"));
            case BOOKING_CANCELLED, MILESTONE_NOT_FOUND, NOT_CORRECTABLE_STATE, PENDING_EXISTS -> Optional.empty();
        };
    }

    private String blocked(int milestoneNo, CorrectionRejectionReason reason, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute(
                PROBLEM, "実績 " + milestoneNo + " は訂正できません。" + TrackingRecordViews.correctionBlocker(reason));
        return TO_DETAIL;
    }

    private String formView(Target target, MilestoneCorrectionForm form, Model model) {
        model.addAttribute("trackingNumber", trackingNumber(target));
        model.addAttribute("milestoneNo", target.milestone().milestoneNo());
        model.addAttribute("current", TrackingRecordViews.correctionValue(target.milestone()));
        model.addAttribute("correctionForm", form);
        model.addAttribute(
                "kinds",
                Arrays.stream(MilestoneKind.values())
                        .map(kind -> new TrackingRecordController.Option(kind.name(), TrackingRecordViews.kind(kind)))
                        .toList());
        model.addAttribute("fieldLabels", FIELD_LABELS);
        return FORM_VIEW;
    }

    /** 担当範囲の追跡記録と対象の実績（どちらかがなければ 404）。 */
    private Target target(String trackingNumber, int milestoneNo, AuthenticatedActor actor) {
        TrackingRecord trackingRecord = TrackingRecordViews.parseTrackingNumber(trackingNumber)
                .flatMap(number -> queryService.detail(number, actor))
                .orElseThrow(this::notFound);
        Milestone milestone = trackingRecord.milestones().stream()
                .filter(candidate -> candidate.milestoneNo() == milestoneNo)
                .findFirst()
                .orElseThrow(this::notFound);
        return new Target(trackingRecord, milestone);
    }

    private record Target(TrackingRecord trackingRecord, Milestone milestone) {}

    private static String trackingNumber(Target target) {
        return target.trackingRecord().trackingNumber().value();
    }

    /** 状態を変える流れの POST の前の確かめ。範囲の外なら試行を記録して 404。 */
    private void rejectOutOfScope(String trackingNumber, AuthenticatedActor actor) {
        TrackingNumber number =
                TrackingRecordViews.parseTrackingNumber(trackingNumber).orElseThrow(this::notFound);
        if (queryService.outOfScope(number, actor)) {
            throw outOfScope.recordAndNotFound(actor, number.value());
        }
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
