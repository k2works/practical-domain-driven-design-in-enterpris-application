package com.example.cargotracker.identity.interfaces.web;

import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailProblem;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQuery;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQueryService;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailResult;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * 社内業務 Web の監査証跡の照会（S-21。監査担当者。US-17。Bolt 68。CP-68-3）。条件を指定するまで照会しない。照会は GET だけで、書き換える
 * 操作はない。
 */
@Controller
public class AuditRecordController {

    private static final String VIEW = "identity/audit-records/list";
    private static final String PROBLEM = "problem";
    private static final String DATE_PROBLEM = "開始日と終了日を 2026-11-01 の形で指定してください";

    private final AuditTrailQueryService queryService;

    public AuditRecordController(AuditTrailQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/staff/audit-records")
    public String list(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "") String targetType,
            @RequestParam(defaultValue = "") String targetId,
            @RequestParam(defaultValue = "1") String page,
            AuthenticatedActor actor,
            Model model) {
        model.addAttribute("targetTypes", AuditTrailViews.targetTypes());
        model.addAttribute("periodLimit", AuditTrailViews.periodLimit());
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("targetType", targetType);
        model.addAttribute("targetId", targetId);
        // 期間を指定するまでは、照会せずに入力の欄だけを示す
        if (from != null || to != null) {
            search(new Input(from, to, targetType, targetId, page), actor, model);
        }
        return VIEW;
    }

    private void search(Input input, AuthenticatedActor actor, Model model) {
        Optional<LocalDate> start = date(input.from());
        Optional<LocalDate> end = date(input.to());
        if (start.isEmpty() || end.isEmpty()) {
            model.addAttribute(PROBLEM, DATE_PROBLEM);
            return;
        }
        Optional<Integer> page = number(input.page());
        if (page.isEmpty()) {
            model.addAttribute(PROBLEM, AuditTrailViews.message(AuditTrailProblem.PAGE_OUT_OF_RANGE));
            return;
        }
        show(
                queryService.search(
                        actor,
                        new AuditTrailQuery(start.get(), end.get(), input.targetType(), input.targetId(), page.get())),
                model);
    }

    /** 画面に入れられた照会の条件。 */
    private record Input(String from, String to, String targetType, String targetId, String page) {}

    private static void show(AuditTrailResult result, Model model) {
        switch (result) {
            case AuditTrailResult.Found(var entries, var page, var hasNext, var limit, var inspection) -> {
                model.addAttribute("entries", AuditTrailViews.rows(entries));
                model.addAttribute("inspection", AuditTrailViews.inspection(inspection));
                model.addAttribute("page", page);
                model.addAttribute("hasNext", hasNext);
                model.addAttribute("limit", limit);
                // このページの先頭が、条件に合う記録の何件目か
                model.addAttribute("first", (long) (page - 1) * limit + 1);
            }
            case AuditTrailResult.Invalid(var problem) -> model.addAttribute(PROBLEM, AuditTrailViews.message(problem));
            case AuditTrailResult.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    private static Optional<Integer> number(String text) {
        try {
            return Optional.of(Integer.parseInt(text));
        } catch (NumberFormatException _) {
            return Optional.empty();
        }
    }

    private static Optional<LocalDate> date(String text) {
        try {
            return Optional.ofNullable(text).map(LocalDate::parse);
        } catch (DateTimeParseException _) {
            return Optional.empty();
        }
    }
}
