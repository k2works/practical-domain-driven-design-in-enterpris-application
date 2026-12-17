package com.example.cargotracker.tracking.application.internal.eventhandlers;

import com.example.cargotracker.routing.domain.events.RouteReassignmentRefused;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.application.internal.commandservices.RouteReassignmentRefusalCases;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.util.Optional;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

/**
 * DE-36 再設計の追従を拒否された（見積り・予約）を受けて、再設計のずれの有人案件を起票する（W13 の H-3。Bolt 88）。案件の追跡記録があれば
 * 追跡番号つきの再設計の案件、なければ荷主だけの見積り相談の案件にする。起票元キーは案件・経路版・対象・理由なので、再配信で重複しない。
 * 別のトランザクションで動く。起票できないときは例外にして再配信させる。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code TrackingConfiguration} が担う。
 */
@Service
public class RouteReassignmentRefusedEventHandler {

    private final RouteReassignmentRefusalCases refusalCases;
    private final TrackingRecordRepository trackingRecords;

    public RouteReassignmentRefusedEventHandler(
            RouteReassignmentRefusalCases refusalCases, TrackingRecordRepository trackingRecords) {
        this.refusalCases = refusalCases;
        this.trackingRecords = trackingRecords;
    }

    @ApplicationModuleListener
    public void on(RouteReassignmentRefused event) {
        Optional<TrackingNumber> tracking =
                trackingRecords.findByRoutingCaseNumber(event.caseNumber()).map(TrackingRecord::trackingNumber);
        refusalCases.open(
                event.routingCaseId().toString(),
                event.caseNumber(),
                event.routeVersionNo(),
                event.previousRouteVersionNo(),
                event.target(),
                event.reason(),
                event.shipperCompanyId(),
                tracking.orElse(null),
                new UserId(event.operatorUserId()),
                tracking.map(number -> "。影響する追跡番号 " + number.value()).orElse("。追跡記録はまだない"));
    }
}
