package com.example.cargotracker.routing.infrastructure.config;

import com.example.cargotracker.booking.interfaces.api.BookingAmendmentRequestQuery;
import com.example.cargotracker.booking.interfaces.api.RouteReassignment;
import com.example.cargotracker.quotation.interfaces.api.RouteAssignment;
import com.example.cargotracker.quotation.interfaces.api.RouteConditionQuery;
import com.example.cargotracker.quotation.interfaces.api.RouteRedesignNotification;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacement;
import com.example.cargotracker.routing.application.internal.commandservices.RoutingCaseCommandService;
import com.example.cargotracker.routing.application.internal.eventhandlers.AmendmentRouteRedesignEventHandler;
import com.example.cargotracker.routing.application.internal.eventhandlers.BookingRouteReassignmentEventHandler;
import com.example.cargotracker.routing.application.internal.eventhandlers.ConfirmedRouteEvaluationEventHandler;
import com.example.cargotracker.routing.application.internal.eventhandlers.QuotationRouteAssignmentEventHandler;
import com.example.cargotracker.routing.application.internal.eventhandlers.QuotationRouteRedesignEventHandler;
import com.example.cargotracker.routing.application.internal.eventhandlers.QuotationRouteReplacementEventHandler;
import com.example.cargotracker.routing.application.internal.eventhandlers.RoutingCaseOpeningEventHandler;
import com.example.cargotracker.routing.application.internal.eventhandlers.VoyageUpdateEventHandler;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.BookingAmendmentRequests;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.BookingRouteReassignments;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.QuotationRouteAssignments;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.QuotationRouteConditions;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.QuotationRouteRedesigns;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.QuotationRouteReplacements;
import com.example.cargotracker.routing.application.internal.queryservices.RoutingAmendmentNoticeQueryService;
import com.example.cargotracker.routing.application.internal.queryservices.RoutingCaseQueryService;
import com.example.cargotracker.routing.application.internal.queryservices.RoutingCaseScope;
import com.example.cargotracker.routing.domain.model.aggregates.ConnectionRuleRepository;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseNumberIssuer;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseRepository;
import com.example.cargotracker.routing.domain.model.aggregates.VoyageRepository;
import com.example.cargotracker.routing.domain.model.rules.InfoFreshnessPolicy;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import com.example.cargotracker.routing.infrastructure.persistence.MyBatisRoutingCaseNumberIssuer;
import com.example.cargotracker.shared.domain.BusinessOperationRecorder;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 経路設計コンテキストの組み立て。アプリケーションサービスに送信アダプターと、見積りの公開 API をつなぐ（Bolt 17）。
 */
@Configuration(proxyBeanMethods = false)
public class RoutingConfiguration {

    /** 見積りの公開 API（経路条件の照会）を経路設計の経路条件に変える腐敗防止層。 */
    @Bean
    QuotationRouteConditions quotationRouteConditions(RouteConditionQuery routeConditionQuery) {
        return new QuotationRouteConditions(routeConditionQuery);
    }

    /** DE-16 を受けて経路設計案件を作る（Spring Modulith のイベントの記録を経て、別のトランザクションで動く）。 */
    @Bean
    RoutingCaseOpeningEventHandler routingCaseOpeningEventHandler(
            RoutingCaseRepository repository,
            RoutingCaseNumberIssuer numberIssuer,
            QuotationRouteConditions routeConditions) {
        return new RoutingCaseOpeningEventHandler(repository, numberIssuer, routeConditions);
    }

    /** 見積りの公開 API（経路の割当て）を呼ぶ腐敗防止層（ADR-014。Bolt 20）。 */
    @Bean
    QuotationRouteAssignments quotationRouteAssignments(RouteAssignment routeAssignment) {
        return new QuotationRouteAssignments(routeAssignment);
    }

    /** DE-05 を受けて見積りに経路版を割り当てる（Spring Modulith のイベントの記録を経て、別のトランザクションで動く。Bolt 20）。 */
    @Bean
    QuotationRouteAssignmentEventHandler quotationRouteAssignmentEventHandler(
            RoutingCaseRepository repository,
            QuotationRouteAssignments routeAssignments,
            QuotationRouteRedesigns routeRedesigns) {
        return new QuotationRouteAssignmentEventHandler(repository, routeAssignments, routeRedesigns);
    }

    /** 見積りの公開 API（経路の差し替え）を呼ぶ腐敗防止層（US-08 AC1。Bolt 84-1）。 */
    @Bean
    QuotationRouteReplacements quotationRouteReplacements(RouteReplacement routeReplacement) {
        return new QuotationRouteReplacements(routeReplacement);
    }

    /** DE-34 を受けて見積りに割り当てた経路版を差し替える（別のトランザクションで動く。Bolt 84-1）。 */
    @Bean
    QuotationRouteReplacementEventHandler quotationRouteReplacementEventHandler(
            RoutingCaseRepository repository,
            QuotationRouteReplacements routeReplacements,
            QuotationRouteRedesigns routeRedesigns,
            ApplicationEventPublisher eventPublisher) {
        return new QuotationRouteReplacementEventHandler(repository, routeReplacements, routeRedesigns, eventPublisher);
    }

    /** 予約の公開 API（経路の割当て直し）を呼ぶ腐敗防止層（US-08 AC1。Bolt 84-2）。 */
    @Bean
    BookingRouteReassignments bookingRouteReassignments(RouteReassignment routeReassignment) {
        return new BookingRouteReassignments(routeReassignment);
    }

    /** 予約の公開 API（承認した変更の申請の照会）を呼ぶ腐敗防止層（D-200。Bolt 122）。 */
    @Bean
    BookingAmendmentRequests bookingAmendmentRequests(BookingAmendmentRequestQuery query) {
        return new BookingAmendmentRequests(query);
    }

    /** 再設計の画面と候補の比較に出す、荷主の申請の内容と理由の照会（D-200。Bolt 122）。 */
    @Bean
    RoutingAmendmentNoticeQueryService routingAmendmentNoticeQueryService(BookingAmendmentRequests requests) {
        return new RoutingAmendmentNoticeQueryService(requests);
    }

    /** DE-34 を受けて予約に新しい経路版を割り当てる（別のトランザクションで動く。Bolt 84-2）。 */
    @Bean
    BookingRouteReassignmentEventHandler bookingRouteReassignmentEventHandler(
            BookingRouteReassignments reassignments,
            RoutingCaseRepository repository,
            ApplicationEventPublisher eventPublisher) {
        return new BookingRouteReassignmentEventHandler(reassignments, repository, eventPublisher);
    }

    /** 見積りの公開 API（再設計要の伝達）を呼ぶ腐敗防止層（ADR-014。Bolt 37e2）。 */
    @Bean
    QuotationRouteRedesigns quotationRouteRedesigns(RouteRedesignNotification notification) {
        return new QuotationRouteRedesigns(notification);
    }

    /** DE-06 を受けて見積りに再設計要の印を付ける（別のトランザクションで動く。Bolt 37e2）。 */
    @Bean
    QuotationRouteRedesignEventHandler quotationRouteRedesignEventHandler(QuotationRouteRedesigns routeRedesigns) {
        return new QuotationRouteRedesignEventHandler(routeRedesigns);
    }

    /**
     * 情報鮮度の判定（US-06 AC4、D-89。Bolt 37b2）。許容時間は追跡・データ責任者が差し替える値なので設定から受ける
     * （既定は application.properties の 24 時間。設定がなければ起動で落ち、正でなければ規則が拒む）。設定のクラスは作らない
     * （このパッケージには Configuration のクラスだけを置く。層の規則）。
     */
    @Bean
    InfoFreshnessPolicy infoFreshnessPolicy(
            @Value("${cargotracker.routing.info-freshness-tolerance}") Duration tolerance) {
        return new InfoFreshnessPolicy(tolerance);
    }

    /** DE-12 を受けて経路設計の航海を書く（Spring Modulith のイベントの記録を経て、別のトランザクションで動く。Bolt 39e）。 */
    @Bean
    VoyageUpdateEventHandler voyageUpdateEventHandler(
            VoyageRepository repository, ApplicationEventPublisher eventPublisher) {
        return new VoyageUpdateEventHandler(repository, eventPublisher);
    }

    /** DE-30 を受けて確定した経路を評価する（航海の更新のコミットの後に、別のトランザクションで動く。Bolt 39f）。 */
    @Bean
    ConfirmedRouteEvaluationEventHandler confirmedRouteEvaluationEventHandler(
            RoutingCaseRepository repository, RoutingCaseCommandService commandService) {
        return new ConfirmedRouteEvaluationEventHandler(repository, commandService);
    }

    /** DE-37 を受けて、予約が合意している確定した経路を再設計要にする（承認のコミットの後に、別のトランザクションで動く。Bolt 99-2）。 */
    @Bean
    AmendmentRouteRedesignEventHandler amendmentRouteRedesignEventHandler(RoutingCaseCommandService commandService) {
        return new AmendmentRouteRedesignEventHandler(commandService);
    }

    @Bean
    RoutingCaseCommandService routingCaseCommandService(
            QuotationRouteConditions routeConditions,
            RoutingCaseRepository repository,
            VoyageRepository voyageRepository,
            ConnectionRuleRepository connectionRuleRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            InfoFreshnessPolicy infoFreshnessPolicy,
            RoutingCaseScope routingCaseScope,
            BusinessOperationRecorder businessOperationRecorder) {
        return new RoutingCaseCommandService(
                routeConditions,
                repository,
                voyageRepository,
                connectionRuleRepository,
                eventPublisher,
                clock,
                infoFreshnessPolicy,
                routingCaseScope,
                businessOperationRecorder);
    }

    @Bean
    RoutingCaseQueryService routingCaseQueryService(
            RoutingCaseRepository repository,
            RoutingCaseScope routingCaseScope,
            VoyageRepository voyageRepository,
            InfoFreshnessPolicy infoFreshnessPolicy) {
        return new RoutingCaseQueryService(repository, routingCaseScope, voyageRepository, infoFreshnessPolicy);
    }

    /** 社内の経路設計案件の担当範囲の判定（照会とコマンドのサービスが使う。Bolt 38g）。 */
    @Bean
    RoutingCaseScope routingCaseScope(RoutingCaseRepository repository) {
        return new RoutingCaseScope(repository);
    }

    /** 起動時に、今年と来年（日本時間）の案件番号の採番の行を用意する（業務番号と同じ。D-13）。 */
    @Bean
    ApplicationRunner routingCaseNumberYearPreparation(MyBatisRoutingCaseNumberIssuer issuer, Clock clock) {
        return args -> {
            int year = RoutingCaseNumber.yearOf(new UtcInstant(clock.instant()));
            issuer.prepareYear(year);
            issuer.prepareYear(year + 1);
        };
    }
}
