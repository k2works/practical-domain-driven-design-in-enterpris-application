package com.example.cargotracker.routing.application.internal.eventhandlers;

import com.example.cargotracker.routing.application.internal.outboundservices.acl.QuotationRouteRedesigns;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.QuotationRouteReplacements;
import com.example.cargotracker.routing.domain.events.RouteReassignmentRefused;
import com.example.cargotracker.routing.domain.events.RouteRedesignConfirmed;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseRepository;
import com.example.cargotracker.routing.domain.model.entities.RouteCandidate;
import com.example.cargotracker.routing.domain.model.entities.RouteVersion;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignRecord;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

/**
 * DE-34 再設計で新しい経路版を確定した を経路設計の中で受け、見積りの公開 API で依頼元の見積りに割り当てた経路版を差し替える
 * （US-08 AC1。Bolt 84-1）。見積りは経路設計のイベントを購読しない（依存が循環する）。確定した候補の区間は案件から読み、写しを渡す。
 * 経路設計の確定のコミットの後に、非同期で、新しいトランザクションの中で処理する。差し替えは冪等なので、再配信はそのまま呼ぶ。
 * 見積りが業務の理由で差し替えなかった（置換済み・予約確定済みなど）ときは、警告のログを残して終える（経路設計の確定は戻さない。
 * 結果整合の手がかりをログに残す。見積りと予約・追跡への割当ては別の Bolt）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code RoutingConfiguration} が担う。
 */
@Service
public class QuotationRouteReplacementEventHandler {

    private static final Logger LOG = LoggerFactory.getLogger(QuotationRouteReplacementEventHandler.class);

    private final RoutingCaseRepository repository;
    private final QuotationRouteReplacements routeReplacements;
    private final QuotationRouteRedesigns routeRedesigns;
    private final ApplicationEventPublisher eventPublisher;

    public QuotationRouteReplacementEventHandler(
            RoutingCaseRepository repository,
            QuotationRouteReplacements routeReplacements,
            QuotationRouteRedesigns routeRedesigns,
            ApplicationEventPublisher eventPublisher) {
        this.repository = repository;
        this.routeReplacements = routeReplacements;
        this.routeRedesigns = routeRedesigns;
        this.eventPublisher = eventPublisher;
    }

    @ApplicationModuleListener
    public void on(RouteRedesignConfirmed event) {
        RoutingCaseNumber number = RoutingCaseNumber.parse(event.caseNumber());
        Optional<RoutingCase> routingCase = repository.findByNumberForRouteAssignment(number);
        Optional<RouteCandidate> confirmed =
                routingCase.flatMap(found -> confirmedCandidateOf(found, event.routeVersionNo()));
        if (confirmed.isEmpty()) {
            LOG.warn(
                    "DE-34 の確定した候補が見つからないため見積りの経路版を差し替えなかった: 案件 {}、経路版 {}、見積り {}",
                    event.caseNumber(),
                    event.routeVersionNo(),
                    event.quotationId());
            return;
        }
        Optional<String> notReplaced = routeReplacements.reassign(
                event.quotationId(),
                number,
                event.previousRouteVersionNo(),
                event.routeVersionNo(),
                event.approvedAt(),
                confirmed.get().legs());
        if (notReplaced.isPresent()) {
            LOG.warn(
                    "DE-34 の経路版を見積りに差し替えなかった: 案件 {}、経路版 {}、見積り {}、理由 {}",
                    event.caseNumber(),
                    event.routeVersionNo(),
                    event.quotationId(),
                    notReplaced.get());
            if (RouteReassignmentRefused.requiresAttention(notReplaced.get())) {
                eventPublisher.publishEvent(new RouteReassignmentRefused(
                        event.routingCaseId(),
                        event.caseNumber(),
                        event.routeVersionNo(),
                        event.previousRouteVersionNo(),
                        RouteReassignmentRefused.TARGET_QUOTATION,
                        notReplaced.get(),
                        event.quotationId(),
                        routingCase.orElseThrow().shipperCompanyId(),
                        event.approvedBy()));
            }
            return;
        }
        redesignOf(routingCase.orElseThrow(), event.routeVersionNo())
                .ifPresent(redesign -> notifyRedesignRequired(event, number, redesign));
    }

    /** 経路版の再設計要の記録（状態ではなく記録の有無で見る。DE-05 の listener と同じ。Bolt 37e2）。 */
    private static Optional<RedesignRecord> redesignOf(RoutingCase routingCase, int routeVersionNo) {
        return routingCase.routeVersions().stream()
                .filter(version -> version.routeVersionNo() == routeVersionNo)
                .findFirst()
                .flatMap(RouteVersion::redesign);
    }

    /**
     * 差し替えた経路版が再設計要なら、同じトランザクションで続けて再設計要を伝える（DE-06 が DE-34 より先に届いていた。そのとき見積りは
     * まだ旧版を指していて印を付けられなかった）。時刻は再設計要の記録の時刻（DE-06 の時刻と同じ）。
     */
    private void notifyRedesignRequired(
            RouteRedesignConfirmed event, RoutingCaseNumber number, RedesignRecord redesign) {
        routeRedesigns
                .notifyRedesignRequired(number, event.routeVersionNo(), redesign.requiredAt())
                .ifPresent(reason -> LOG.warn(
                        "DE-34 の経路版の再設計要を見積りに続けて伝えなかった: 案件 {}、経路版 {}、見積り {}、理由 {}",
                        event.caseNumber(),
                        event.routeVersionNo(),
                        event.quotationId(),
                        reason));
    }

    private static Optional<RouteCandidate> confirmedCandidateOf(RoutingCase routingCase, int routeVersionNo) {
        return routingCase.confirmedCandidateOf(routeVersionNo);
    }
}
