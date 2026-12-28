package com.example.cargotracker.tracking.application.internal.eventhandlers;

import com.example.cargotracker.routing.domain.events.RouteRedesignConfirmed;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.application.internal.commandservices.RouteReassignmentRefusalCases;
import com.example.cargotracker.tracking.application.internal.outboundservices.acl.BookingAmendmentStates;
import com.example.cargotracker.tracking.application.internal.outboundservices.acl.RoutingScheduledLegs;
import com.example.cargotracker.tracking.domain.model.aggregates.ScheduleReassignmentChange;
import com.example.cargotracker.tracking.domain.model.aggregates.ScheduleReassignmentRefusal;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.Schedule;
import com.example.cargotracker.tracking.domain.model.valueobjects.ScheduledLeg;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

/**
 * DE-34 再設計で新しい経路版を確定した を受けて、追跡の予定を新しい経路版に置き換える（US-08 AC1、T-INV-08・T-INV-10。Bolt 84-3）。
 * 経路設計の公開 API から新しい経路版の区間を引き、案件の追跡記録の行を押さえて {@code reassignSchedule} する。実績は変えず、採用済みの出発の
 * 実績がある区間まではそのまま、当初の到着予定は新しい経路版の到着予定にする（Bolt 84-3 の計画 CP-843-1〜3）。見積り・予約の更新とは別の
 * listener で、どれも冪等なので、どれかが失敗して再配信されても互いに影響しない。
 *
 * <p>経路設計の確定のコミットの後に、非同期で、新しいトランザクションの中で処理する。追跡のない案件（予約を確定していない）は正常なので何もしない。
 * 再配信で直らない理由（取消済み・完了・案件と経路版の不一致・実行済みの区間の変化・区間がない・予定の規則に合わない）は、警告のログを残して終える
 * （経路設計の確定は戻さない）。同時の実績の登録に負けた側は版の競合で戻り、再配信でやり直す。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code TrackingConfiguration} が担う。
 */
@Service
public class TrackingRouteRedesignEventHandler {

    private static final Logger LOG = LoggerFactory.getLogger(TrackingRouteRedesignEventHandler.class);

    private final TrackingRecordRepository repository;
    private final RoutingScheduledLegs scheduledLegs;
    private final RouteReassignmentRefusalCases refusalCases;
    private final BookingAmendmentStates amendmentStates;

    public TrackingRouteRedesignEventHandler(
            TrackingRecordRepository repository,
            RoutingScheduledLegs scheduledLegs,
            RouteReassignmentRefusalCases refusalCases,
            BookingAmendmentStates amendmentStates) {
        this.repository = repository;
        this.scheduledLegs = scheduledLegs;
        this.refusalCases = refusalCases;
        this.amendmentStates = amendmentStates;
    }

    @ApplicationModuleListener
    public void on(RouteRedesignConfirmed event) {
        Optional<TrackingRecord> found = repository.findByRoutingCaseNumberForUpdate(event.caseNumber());
        if (found.isEmpty()) {
            return;
        }
        if (!bookingAccepts(event, found.get())) {
            return;
        }
        Optional<Schedule> newSchedule = newScheduleOf(event);
        if (newSchedule.isEmpty()) {
            return;
        }
        switch (found.get().reassignSchedule(event.caseNumber(), event.previousRouteVersionNo(), newSchedule.get())) {
            case ScheduleReassignmentChange.Changed(TrackingRecord changed) ->
                repository.saveScheduleReassignment(changed);
            case ScheduleReassignmentChange.Unchanged _ -> {
                // 同じ経路版の再配信。何もしない
            }
            case ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal reason) -> {
                LOG.warn(
                        "DE-34 の経路版を追跡の予定に置き換えなかった: 案件 {}、経路版 {}、追跡番号 {}、理由 {}",
                        event.caseNumber(),
                        event.routeVersionNo(),
                        found.get().trackingNumber().value(),
                        reason);
                if (reason.requiresAttention()) {
                    openCase(event, found.get(), reason);
                }
            }
        }
    }

    /**
     * 予約が新しい経路版を受けるか。受けないなら警告のログを残して false。変更の承認が起こした再設計は、変更中の予約だけが受ける（取りやめた後に届いた
     * ものは入れない。予約が有人案件にする。D-199 の H-3b）。それ以外の再設計は、予約が新しい経路版を受けないとき（変更中で、承認した変更が経路に影響しない）
     * は入れない。追跡だけが置き換わって予約の合意と食い違わないようにする（D-204）。
     */
    private boolean bookingAccepts(RouteRedesignConfirmed event, TrackingRecord tracking) {
        String trackingNumber = tracking.trackingNumber().value();
        boolean accepted = event.amendmentTriggered()
                ? amendmentStates.acceptsAmendmentRedesign(trackingNumber, event.routeVersionNo())
                : amendmentStates.acceptsRedesign(trackingNumber, event.routeVersionNo());
        if (!accepted) {
            LOG.warn(
                    "DE-34 の経路版を追跡の予定に置き換えなかった（予約が新しい経路版を受けない）: 案件 {}、経路版 {}、追跡番号 {}",
                    event.caseNumber(),
                    event.routeVersionNo(),
                    trackingNumber);
        }
        return accepted;
    }

    /** ずれが残る拒否は、有人案件にして運用で気づけるようにする（W13 の H-3。Bolt 88）。 */
    private void openCase(RouteRedesignConfirmed event, TrackingRecord tracking, ScheduleReassignmentRefusal reason) {
        refusalCases.open(
                event.caseNumber(),
                event.routeVersionNo(),
                event.previousRouteVersionNo(),
                "追跡",
                reason.name(),
                tracking.shipperCompanyId(),
                tracking.trackingNumber(),
                new UserId(event.approvedBy()),
                "。影響する追跡番号 " + tracking.trackingNumber().value());
    }

    /** 新しい経路版の区間を経路設計の公開 API から引いて予定にする。区間がない・予定の規則に合わないときは警告のログを残して空（再配信で直らない）。 */
    private Optional<Schedule> newScheduleOf(RouteRedesignConfirmed event) {
        List<ScheduledLeg> legs = scheduledLegs.confirmedLegsOf(event.caseNumber(), event.routeVersionNo());
        if (legs.isEmpty()) {
            LOG.warn("新しい経路版の区間がないため追跡の予定を置き換えなかった: 案件 {}、経路版 {}", event.caseNumber(), event.routeVersionNo());
            return Optional.empty();
        }
        try {
            return Optional.of(new Schedule(event.caseNumber(), event.routeVersionNo(), legs));
        } catch (IllegalArgumentException invalid) {
            LOG.warn(
                    "新しい経路版の区間が追跡の予定の規則に合わないため置き換えなかった: 案件 {}、経路版 {}、理由 {}",
                    event.caseNumber(),
                    event.routeVersionNo(),
                    invalid.getMessage());
            return Optional.empty();
        }
    }
}
