package com.example.cargotracker.routing.application.internal.eventhandlers;

import com.example.cargotracker.routing.application.internal.outboundservices.acl.BookingRouteReassignments;
import com.example.cargotracker.routing.domain.events.RouteRedesignConfirmed;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

/**
 * DE-34 再設計で新しい経路版を確定した を経路設計の中で受け、予約の公開 API で見積りの予約に新しい経路版を指す予約版を足させる
 * （US-08 AC1、B-INV-08。Bolt 84-2）。見積りへの差し替え（{@link QuotationRouteReplacementEventHandler}）とは別の listener で、
 * どちらも冪等なので、どちらかが失敗して再配信されても互いに影響しない。経路設計の確定のコミットの後に、非同期で、新しい
 * トランザクションの中で処理する。予約のない見積り（予約を確定していない）は正常なのでログを残さない。予約が業務の理由で割り当てなかった
 * （取消済み・配送完了・変更中・経路版の不一致）ときは、警告のログを残して終える（経路設計の確定は戻さない）。追跡は Bolt 84-3。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code RoutingConfiguration} が担う。
 */
@Service
public class BookingRouteReassignmentEventHandler {

    private static final Logger LOG = LoggerFactory.getLogger(BookingRouteReassignmentEventHandler.class);

    /** 予約を確定していない見積りの再設計では、予約がないのが正常（ログを残さない理由）。 */
    private static final String BOOKING_NOT_FOUND = "BOOKING_NOT_FOUND";

    private final BookingRouteReassignments reassignments;

    public BookingRouteReassignmentEventHandler(BookingRouteReassignments reassignments) {
        this.reassignments = reassignments;
    }

    @ApplicationModuleListener
    public void on(RouteRedesignConfirmed event) {
        reassignments
                .reassign(
                        event.quotationId(),
                        event.caseNumber(),
                        event.previousRouteVersionNo(),
                        event.routeVersionNo(),
                        event.approvedBy(),
                        event.approvedAt())
                .filter(reason -> !BOOKING_NOT_FOUND.equals(reason))
                .ifPresent(reason -> LOG.warn(
                        "DE-34 の経路版を予約に割り当てなかった: 案件 {}、経路版 {}、見積り {}、理由 {}",
                        event.caseNumber(),
                        event.routeVersionNo(),
                        event.quotationId(),
                        reason));
    }
}
