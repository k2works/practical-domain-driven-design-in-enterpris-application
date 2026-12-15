package com.example.cargotracker.tracking.application.internal.commandservices;

import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.application.internal.outboundservices.acl.RoutingScheduledLegs;
import com.example.cargotracker.tracking.domain.model.aggregates.ScheduleReassignmentChange;
import com.example.cargotracker.tracking.domain.model.aggregates.ScheduleReassignmentRefusal;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.Schedule;
import com.example.cargotracker.tracking.domain.model.valueobjects.ScheduledLeg;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 予約の変更の取りやめを、追跡の予定に反映する入力ポート（US-05 AC4。Bolt 101-3、台帳 D-198）。経路の再設計の確定で追跡の予定は新しい
 * 経路版に入れ替わっている（DE-34）ので、予約が変更前の合意の経路版へ戻るときに、予定も同じ経路版へ戻す。経路設計の案件は新しい経路版のまま
 * 残す（履歴。人が決定）。予約の取りやめのトランザクションの中で呼ぶので、呼び手のトランザクションがなければ失敗する。
 *
 * <p>戻す先の区間は、経路設計の公開 API から確定の記録で引く（置換済みの経路版でも引ける）。実績は変えない。戻せない理由（区間が引けない・
 * 予定の規則に合わない・実行済みの区間が変わる）は、取りやめを妨げず、有人案件を起票して運用で気づけるようにする（DE-34 の拒否と同じ扱い）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code TrackingConfiguration} が担う。
 */
@Service
public class TrackingScheduleRestoreService {

    private static final Logger LOG = LoggerFactory.getLogger(TrackingScheduleRestoreService.class);

    private final TrackingRecordRepository repository;
    private final RoutingScheduledLegs scheduledLegs;
    private final RouteReassignmentRefusalCases refusalCases;

    public TrackingScheduleRestoreService(
            TrackingRecordRepository repository,
            RoutingScheduledLegs scheduledLegs,
            RouteReassignmentRefusalCases refusalCases) {
        this.repository = repository;
        this.scheduledLegs = scheduledLegs;
        this.refusalCases = refusalCases;
    }

    /**
     * 追跡の予定を、予約が戻る経路版へ戻す。追跡の記録の行を押さえるので、呼び手のトランザクションが終わるまで実績の登録・採用は待つ。
     *
     * @param bookingId 取りやめる予約（追跡の予約と一致しなければ、追跡が始まっていない扱い）
     * @param trackingNumber 追跡番号
     * @param routeVersionNo 戻す先の経路版（予約の合意の版）
     * @param operator 取りやめた営業担当者（有人案件の起票者に記録する）
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public TrackingScheduleRestoreOutcome restore(
            UUID bookingId, TrackingNumber trackingNumber, int routeVersionNo, UserId operator) {
        Optional<TrackingRecord> found = repository
                .findByTrackingNumberForUpdate(trackingNumber)
                .filter(trackingRecord -> trackingRecord.bookingId().equals(bookingId));
        if (found.isEmpty()) {
            return TrackingScheduleRestoreOutcome.TRACKING_NOT_STARTED;
        }
        TrackingRecord tracking = found.get();
        int currentVersion = tracking.schedule().routeVersionNo();
        if (currentVersion == routeVersionNo) {
            return TrackingScheduleRestoreOutcome.UNCHANGED;
        }
        String caseNumber = tracking.schedule().routingCaseNumber();
        Optional<Schedule> target = targetOf(caseNumber, routeVersionNo);
        if (target.isEmpty()) {
            openCase(tracking, caseNumber, routeVersionNo, currentVersion, "TARGET_LEGS_UNAVAILABLE", operator);
            return TrackingScheduleRestoreOutcome.NOT_RESTORED;
        }
        return switch (tracking.reassignSchedule(caseNumber, currentVersion, target.get())) {
            case ScheduleReassignmentChange.Changed(TrackingRecord changed) -> {
                repository.saveScheduleReassignment(changed);
                yield TrackingScheduleRestoreOutcome.RESTORED;
            }
            case ScheduleReassignmentChange.Unchanged _ -> TrackingScheduleRestoreOutcome.UNCHANGED;
            case ScheduleReassignmentChange.Refused(ScheduleReassignmentRefusal reason) -> {
                LOG.warn(
                        "取りやめで追跡の予定を戻せなかった: 案件 {}、経路版 {}、追跡番号 {}、理由 {}",
                        caseNumber,
                        routeVersionNo,
                        trackingNumber.value(),
                        reason);
                if (reason.requiresAttention()) {
                    openCase(tracking, caseNumber, routeVersionNo, currentVersion, reason.name(), operator);
                }
                yield TrackingScheduleRestoreOutcome.NOT_RESTORED;
            }
        };
    }

    private Optional<Schedule> targetOf(String caseNumber, int routeVersionNo) {
        List<ScheduledLeg> legs = scheduledLegs.confirmedLegsOf(caseNumber, routeVersionNo);
        if (legs.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Schedule(caseNumber, routeVersionNo, legs));
        } catch (IllegalArgumentException invalid) {
            LOG.warn("戻す先の経路版の区間が追跡の予定の規則に合わない: 案件 {}、経路版 {}、理由 {}", caseNumber, routeVersionNo, invalid.getMessage());
            return Optional.empty();
        }
    }

    private void openCase(
            TrackingRecord tracking,
            String caseNumber,
            int routeVersionNo,
            int currentVersion,
            String reason,
            UserId operator) {
        try {
            refusalCases.open(
                    caseNumber,
                    caseNumber,
                    routeVersionNo,
                    currentVersion,
                    "追跡（変更の取りやめ）",
                    reason,
                    tracking.shipperCompanyId(),
                    tracking.trackingNumber(),
                    operator,
                    "。影響する追跡番号 " + tracking.trackingNumber().value());
        } catch (IllegalStateException unopened) {
            // 起票できない（営業カレンダー未登録など）ときも、予約の取りやめは戻さない。運用はログで気づく
            LOG.error(
                    "取りやめで追跡の予定を戻せず、有人案件も起票できなかった: 案件 {}、追跡番号 {}、理由 {}",
                    caseNumber,
                    tracking.trackingNumber().value(),
                    unopened.getMessage());
        }
    }
}
