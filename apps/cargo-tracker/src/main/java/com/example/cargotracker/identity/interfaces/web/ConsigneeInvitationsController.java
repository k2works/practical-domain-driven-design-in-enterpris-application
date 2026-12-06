package com.example.cargotracker.identity.interfaces.web;

import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeAcceptanceOutcome;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeAcceptanceService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationsQueryService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationsView;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosureScope;
import com.example.cargotracker.platform.web.DateTimeDisplay;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 荷受人の招待（C-12。US-19 AC2。W14 の Bolt 91）。荷受人だけ（{@code /consignee/**}）。招待の一覧と、受諾の画面、受諾した許可の追跡の
 * 4 項目を示す。日本語と英語を併記する。別の企業の許可は 404 にして試行を残す（BR-07）。受諾したら同じ画面へ戻して結果を示す（PRG）。
 */
@Controller
@RequestMapping(ConsigneeInvitationsController.PATH)
public class ConsigneeInvitationsController {

    static final String PATH = "/consignee/invitations";

    private static final String REDIRECT = "redirect:" + PATH + "/";
    private static final String EXPIRED = "EXPIRED";
    private static final String LIST_VIEW = "identity/consignee/invitations";
    private static final String DETAIL_VIEW = "identity/consignee/invitation";

    private final ConsigneeAcceptanceService acceptanceService;
    private final ConsigneeInvitationsQueryService queryService;
    private final IdentityOutOfScopeResponder outOfScope;

    public ConsigneeInvitationsController(
            ConsigneeAcceptanceService acceptanceService,
            ConsigneeInvitationsQueryService queryService,
            IdentityOutOfScopeResponder outOfScope) {
        this.acceptanceService = acceptanceService;
        this.queryService = queryService;
        this.outOfScope = outOfScope;
    }

    /** 招待の一覧。 */
    @GetMapping
    public String list(AuthenticatedActor actor, Model model) {
        return switch (queryService.list(actor)) {
            case ConsigneeInvitationsView.Listing(var grants, var expiredIds) -> {
                Set<UUID> expired = Set.copyOf(expiredIds);
                model.addAttribute(
                        "grants",
                        grants.stream()
                                .map(grant -> row(grant, expired.contains(grant.id())))
                                .toList());
                yield LIST_VIEW;
            }
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    /** 招待の画面。受諾の前は受諾の案内、受諾の後は開示範囲の追跡を示す。 */
    @GetMapping("/{grantId}")
    public String show(@PathVariable UUID grantId, AuthenticatedActor actor, Model model) {
        return switch (queryService.detail(actor, grantId)) {
            case ConsigneeInvitationsView.Detail detail -> {
                render(detail, model);
                yield DETAIL_VIEW;
            }
            case ConsigneeInvitationsView.OutOfScope _ -> throw outOfScope.recordGrantAndNotFound(actor, grantId);
            case ConsigneeInvitationsView.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case ConsigneeInvitationsView.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            case ConsigneeInvitationsView.Listing _ -> throw new IllegalStateException();
        };
    }

    /** 招待を受諾する。 */
    @PostMapping("/{grantId}/acceptance")
    public String accept(
            @PathVariable UUID grantId, AuthenticatedActor actor, Model model, RedirectAttributes redirectAttributes) {
        ConsigneeAcceptanceOutcome outcome = acceptanceService.accept(actor, grantId);
        return switch (outcome) {
            case ConsigneeAcceptanceOutcome.Accepted _ -> {
                redirectAttributes.addFlashAttribute(
                        "result",
                        "招待を受諾しました。次の項目を参照できます。 / You have accepted the invitation. You can view the following items.");
                yield REDIRECT + grantId;
            }
            case ConsigneeAcceptanceOutcome.AlreadyAccepted _ -> {
                redirectAttributes.addFlashAttribute(
                        "result", "すでに受諾済みです。 / You have already accepted this invitation.");
                yield REDIRECT + grantId;
            }
            case ConsigneeAcceptanceOutcome.Expired _ -> {
                redirectAttributes.addFlashAttribute(
                        "problem", "有効期間を過ぎているため、受諾できません。 / The invitation has expired and cannot be accepted.");
                yield REDIRECT + grantId;
            }
            case ConsigneeAcceptanceOutcome.Closed _ -> {
                redirectAttributes.addFlashAttribute("problem", "この招待は無効です。 / This invitation is no longer valid.");
                yield REDIRECT + grantId;
            }
            case ConsigneeAcceptanceOutcome.OutOfScope _ -> throw outOfScope.recordGrantAndNotFound(actor, grantId);
            case ConsigneeAcceptanceOutcome.NotFound _ -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            case ConsigneeAcceptanceOutcome.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    private static void render(ConsigneeInvitationsView.Detail detail, Model model) {
        AccessGrant grant = detail.grant();
        model.addAttribute("view", new InvitationView(grant.id(), kind(grant, detail.expired()), expiry(grant)));
        model.addAttribute("disclosedItems", DisclosureScope.STANDARD.items());
        model.addAttribute(
                "tracking",
                detail.tracking().map(ConsigneeInvitationsController::tracking).orElse(null));
    }

    private static Row row(AccessGrant grant, boolean expired) {
        return new Row(
                grant.id(),
                statusLabel(grant, expired),
                expiry(grant),
                grant.status() == AccessGrantStatus.ACTIVE ? "参照する / View" : "開く / Open");
    }

    private static String kind(AccessGrant grant, boolean expired) {
        if (grant.status() == AccessGrantStatus.INVITED && expired) {
            return EXPIRED;
        }
        return grant.status() == AccessGrantStatus.EXPIRED
                ? EXPIRED
                : grant.status().name();
    }

    private static String statusLabel(AccessGrant grant, boolean expired) {
        return switch (kind(grant, expired)) {
            case "INVITED" -> "招待中 / Invited";
            case "ACTIVE" -> "受諾済み / Accepted";
            case EXPIRED -> "期限切れ / Expired";
            default -> "無効 / Revoked";
        };
    }

    private static String expiry(AccessGrant grant) {
        return DateTimeDisplay.customer(grant.validUntil().instant());
    }

    private static TrackingView tracking(DisclosedTracking disclosed) {
        List<String> milestones = disclosed.milestones().stream()
                .map(m -> m.kind() + " " + m.location() + " " + DateTimeDisplay.customer(m.occurredAt()))
                .toList();
        return new TrackingView(
                disclosed.trackingNumber(),
                DateTimeDisplay.customer(disclosed.estimatedArrival()),
                disclosed.currentStatus(),
                disclosed.lastUpdatedAt().map(DateTimeDisplay::customer).orElse("-"),
                milestones);
    }

    /** 一覧の 1 行。 */
    public record Row(UUID id, String status, String validUntil, String linkLabel) {}

    /** 詳細の招待の状態（INVITED・ACTIVE・EXPIRED・REVOKED のいずれか）。 */
    public record InvitationView(UUID id, String kind, String validUntil) {}

    /** 受諾済みの許可に示す追跡の 4 項目。 */
    public record TrackingView(
            String trackingNumber,
            String estimatedArrival,
            String currentStatus,
            String lastUpdatedAt,
            List<String> milestones) {
        public TrackingView {
            milestones = List.copyOf(milestones);
        }
    }
}
