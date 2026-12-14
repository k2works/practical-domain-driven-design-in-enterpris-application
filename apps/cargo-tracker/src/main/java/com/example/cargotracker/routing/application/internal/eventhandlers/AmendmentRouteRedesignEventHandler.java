package com.example.cargotracker.routing.application.internal.eventhandlers;

import com.example.cargotracker.booking.domain.events.AmendmentRouteRedesignRequested;
import com.example.cargotracker.routing.application.internal.commands.RequestAmendmentRedesignCommand;
import com.example.cargotracker.routing.application.internal.commandservices.ConfirmedRouteEvaluationOutcome;
import com.example.cargotracker.routing.application.internal.commandservices.RoutingCaseCommandService;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

/**
 * DE-37 予約の変更の承認で、経路の再設計を依頼した を購読し、予約が合意している確定した経路版を再設計要にする（US-05 AC4、US-08。Bolt 99-2）。
 * 再設計要にした後は DE-06 が出て、経路設計者が再設計を始められる（US-08 AC3）。承認のコミットの後に、非同期で、新しいトランザクションの中で
 * 処理する。配信は少なくとも 1 回なので、すでに再設計要か別の経路版なら何もしない（冪等）。競合は読み直して 3 回まで繰り返し、3 回とも競合したら
 * 例外を上げて発行記録に残す。案件がないときは警告のログを残して終える。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code RoutingConfiguration} が担う。
 */
@Service
public class AmendmentRouteRedesignEventHandler {

    private static final Logger LOG = LoggerFactory.getLogger(AmendmentRouteRedesignEventHandler.class);

    private static final int MAX_ATTEMPTS = 3;

    private final RoutingCaseCommandService commandService;

    public AmendmentRouteRedesignEventHandler(RoutingCaseCommandService commandService) {
        this.commandService = commandService;
    }

    @ApplicationModuleListener
    public void on(AmendmentRouteRedesignRequested event) {
        RequestAmendmentRedesignCommand command = new RequestAmendmentRedesignCommand(
                RoutingCaseNumber.parse(event.routingCaseNumber()), event.routeVersionNo(), event.requestedAt());
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            ConfirmedRouteEvaluationOutcome outcome = commandService.requestRedesignForAmendment(command);
            if (outcome instanceof ConfirmedRouteEvaluationOutcome.NotFound) {
                LOG.warn(
                        "DE-37 の経路設計案件がないため再設計を依頼しなかった: 案件 {}、経路版 {}、予約 {}",
                        event.routingCaseNumber(),
                        event.routeVersionNo(),
                        event.trackingNumber());
                return;
            }
            if (!(outcome instanceof ConfirmedRouteEvaluationOutcome.Conflict)) {
                return;
            }
        }
        throw new IllegalStateException("経路の再設計の依頼が " + MAX_ATTEMPTS + " 回とも競合した: 案件 " + event.routingCaseNumber()
                + "、予約 " + event.trackingNumber());
    }
}
