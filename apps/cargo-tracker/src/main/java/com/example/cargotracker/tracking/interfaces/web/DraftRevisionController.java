package com.example.cargotracker.tracking.interfaces.web;

import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.tracking.application.internal.commands.ReviseDraftCommand;
import com.example.cargotracker.tracking.application.internal.commandservices.DraftRevisionOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingRecordCommandService;
import com.example.cargotracker.tracking.application.internal.queryservices.TrackingRecordQueryService;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.DraftRevisionRefusal;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.util.Arrays;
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
 * S-13 採用の前の下書き実績の修正（US-13 AC4。Bolt 75）。追跡管理者だけが使う（認可は {@code SecurityConfiguration} の
 * {@code /staff/tracking-records/**} とコマンドの役割の確かめ）。二者確認がないので確認の画面を置かず、直したら S-12 に PRG する。
 * 担当範囲の外は、入力の変換より先に試行を記録して 404 にする。
 */
@Controller
@RequestMapping("/staff/tracking-records/{trackingNumber}/milestones/{milestoneNo}/revision")
public class DraftRevisionController {

    private static final String FORM_VIEW = "tracking/staff/revisions/new";
    private static final String TO_DETAIL = "redirect:/staff/tracking-records/{trackingNumber}";
    private static final String PROBLEM = "problem";
    private static final String CONFLICT_MESSAGE = "ほかの更新が先にこの追跡記録を変更しました。最新の主要実績を確かめ、必要なら、もう一度直してください。";

    /** エラー要約に出す項目の名前。 */
    private static final Map<String, String> FIELD_LABELS =
            Map.of("kind", "種類", "location", "場所", "occurredAt", "発生時刻");

    private final TrackingRecordQueryService queryService;
    private final TrackingRecordCommandService commandService;
    private final TrackingOutOfScopeResponder outOfScope;

    public DraftRevisionController(
            TrackingRecordQueryService queryService,
            TrackingRecordCommandService commandService,
            TrackingOutOfScopeResponder outOfScope) {
        this.queryService = queryService;
        this.commandService = commandService;
        this.outOfScope = outOfScope;
    }

    /** 修正の入力。今の値を初期値にする。直せない実績は S-12 に戻して理由を示す。 */
    @GetMapping
    public String form(
            @PathVariable String trackingNumber,
            @PathVariable int milestoneNo,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        Target target = target(trackingNumber, milestoneNo, actor);
        Optional<DraftRevisionRefusal> blocker = target.trackingRecord().draftRevisionBlocker(milestoneNo);
        if (blocker.isPresent()) {
            return blocked(milestoneNo, blocker.get(), redirectAttributes);
        }
        return formView(
                target,
                MilestoneCorrectionFormConverter.initial(
                        new MilestoneValueForm(),
                        target.milestone(),
                        target.trackingRecord().aggregateVersion()),
                model);
    }

    /** 下書きを直す。直したら PRG で S-12 に戻って結果を示す。 */
    @PostMapping
    public String revise(
            @PathVariable String trackingNumber,
            @PathVariable int milestoneNo,
            @ModelAttribute("revisionForm") MilestoneValueForm form,
            BindingResult bindingResult,
            AuthenticatedActor actor,
            Model model,
            RedirectAttributes redirectAttributes) {
        rejectOutOfScope(trackingNumber, actor);
        Target target = target(trackingNumber, milestoneNo, actor);
        Optional<ReviseDraftCommand> command = MilestoneCorrectionFormConverter.value(
                        form, target.milestone(), bindingResult)
                .map(value -> new ReviseDraftCommand(
                        target.trackingRecord().trackingNumber(), form.getExpectedVersion(), milestoneNo, value));
        if (command.isEmpty()) {
            return formView(target, form, model);
        }
        DraftRevisionOutcome outcome = commandService.reviseDraft(command.get(), actor);
        return switch (outcome) {
            case DraftRevisionOutcome.Revised(int revised) -> {
                redirectAttributes.addFlashAttribute("result", "実績 " + revised + " の下書きを直しました。内容を確かめて採用してください。");
                yield TO_DETAIL;
            }
            case DraftRevisionOutcome.Refused(DraftRevisionRefusal refusal) -> {
                Optional<InputError> inputError = inputError(refusal);
                if (inputError.isEmpty()) {
                    yield blocked(milestoneNo, refusal, redirectAttributes);
                }
                InputError error = inputError.get();
                bindingResult.rejectValue(error.field(), error.field() + ".rejected", error.message());
                yield formView(target, form, model);
            }
            case DraftRevisionOutcome.Conflict _ -> {
                redirectAttributes.addFlashAttribute(PROBLEM, CONFLICT_MESSAGE);
                yield TO_DETAIL;
            }
            case DraftRevisionOutcome.NotFound _ -> throw notFound();
            case DraftRevisionOutcome.OutOfScope _ ->
                throw outOfScope.recordAndNotFound(
                        actor, target.trackingRecord().trackingNumber().value());
            // URL の規則で追跡管理者に限っているので、ここは画面を開いた後に役割が外れたときの守り
            case DraftRevisionOutcome.NotPermitted _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    private record InputError(String field, String message) {}

    /** 入力を直せば受け付ける理由だけが項目の誤り。 */
    private static Optional<InputError> inputError(DraftRevisionRefusal refusal) {
        return switch (refusal) {
            case UNCHANGED -> Optional.of(new InputError("kind", "種類・場所・発生時刻のどれかを今の値から変えてください"));
            case OCCURRED_IN_FUTURE -> Optional.of(new InputError("occurredAt", "いまより前の日時を入力してください"));
            case BOOKING_CANCELLED, MILESTONE_NOT_FOUND, NOT_CANDIDATE -> Optional.empty();
        };
    }

    private String blocked(int milestoneNo, DraftRevisionRefusal refusal, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute(
                PROBLEM, "実績 " + milestoneNo + " の下書きは直せません。" + TrackingRecordViews.draftRevisionBlocker(refusal));
        return TO_DETAIL;
    }

    private String formView(Target target, MilestoneValueForm form, Model model) {
        model.addAttribute(
                "trackingNumber", target.trackingRecord().trackingNumber().value());
        model.addAttribute("milestoneNo", target.milestone().milestoneNo());
        model.addAttribute("current", TrackingRecordViews.correctionValue(target.milestone()));
        model.addAttribute("revisionForm", form);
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

    /** 状態を変える POST の前の確かめ。範囲の外なら試行を記録して 404。 */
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
