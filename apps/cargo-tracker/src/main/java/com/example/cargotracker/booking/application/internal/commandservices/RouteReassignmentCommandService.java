package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.aggregates.RouteReassignmentChange;
import com.example.cargotracker.booking.domain.model.aggregates.RouteReassignmentRefusal;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 再設計で確定した新しい経路版を予約に割り当てる入力ポート（US-08 AC1、B-INV-08。Bolt 84-2）。予約の公開 API
 * （{@code booking.interfaces.api.RouteReassignment}）のアダプターが委ねる。経路設計が DE-34 を受けた listener から呼ぶ。
 * 見積り ID で予約の行を押さえて読み直し（集荷・引渡しの通知と直列にする）、新しい予約版を足したときだけ保存する。
 * 予約のない呼び出しは、予約を確定していない見積りの再設計で正常に起きるので、ログは情報にして「見つからない」を返す。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code BookingConfiguration} が担う。
 */
@Service
public class RouteReassignmentCommandService {

    private static final Logger LOG = LoggerFactory.getLogger(RouteReassignmentCommandService.class);

    private final BookingRepository repository;

    public RouteReassignmentCommandService(BookingRepository repository) {
        this.repository = repository;
    }

    /** 予約の変更の承認によらない再設計の確定を割り当てる。 */
    public RouteReassignmentOutcome reassign(
            UUID quotationId,
            String routingCaseNumber,
            int previousRouteVersionNo,
            int routeVersionNo,
            UUID confirmedBy,
            UtcInstant confirmedAt) {
        return reassign(
                quotationId,
                routingCaseNumber,
                previousRouteVersionNo,
                routeVersionNo,
                confirmedBy,
                confirmedAt,
                false);
    }
    /**
     * 見積りの予約に新しい経路版を割り当てる。
     *
     * @param quotationId 見積り ID
     * @param routingCaseNumber 案件番号の表記
     * @param previousRouteVersionNo 差し替え前の経路版番号
     * @param routeVersionNo 新しい経路版番号
     * @param confirmedBy 新しい経路版を確定した経路設計者の利用者 ID（新しい予約版の確定者・更新者）
     * @param confirmedAt 新しい経路版の確定時刻（新しい予約版の確定の時刻）
     * @param amendmentTriggered 予約の変更の承認による再設計の確定か（真なら、変更中の予約だけが受ける。D-199 の Q-2）
     * @return 割当ての結果
     */
    @Transactional
    public RouteReassignmentOutcome reassign(
            UUID quotationId,
            String routingCaseNumber,
            int previousRouteVersionNo,
            int routeVersionNo,
            UUID confirmedBy,
            UtcInstant confirmedAt,
            boolean amendmentTriggered) {
        Objects.requireNonNull(quotationId, "quotationId");
        Optional<Booking> found = repository.findByQuotationIdForUpdate(quotationId);
        if (found.isEmpty()) {
            LOG.info("新しい経路版を割り当てる予約がない（予約を確定していない見積り）: 見積り {}", quotationId);
            return RouteReassignmentOutcome.BOOKING_NOT_FOUND;
        }
        return switch (found.get()
                .reassignRoute(
                        routingCaseNumber,
                        previousRouteVersionNo,
                        routeVersionNo,
                        confirmedBy,
                        confirmedAt,
                        amendmentTriggered)) {
            case RouteReassignmentChange.Changed(Booking changed) -> {
                repository.saveRouteReassignment(changed, confirmedBy);
                yield RouteReassignmentOutcome.REASSIGNED;
            }
            case RouteReassignmentChange.Unchanged _ -> RouteReassignmentOutcome.ALREADY_REASSIGNED;
            case RouteReassignmentChange.Refused(RouteReassignmentRefusal reason) -> refused(reason);
        };
    }

    private static RouteReassignmentOutcome refused(RouteReassignmentRefusal reason) {
        return switch (reason) {
            case BOOKING_CANCELLED -> RouteReassignmentOutcome.BOOKING_CANCELLED;
            case BOOKING_COMPLETED -> RouteReassignmentOutcome.BOOKING_COMPLETED;
            case BOOKING_UNDER_AMENDMENT -> RouteReassignmentOutcome.BOOKING_UNDER_AMENDMENT;
            case PREVIOUS_VERSION_MISMATCH -> RouteReassignmentOutcome.PREVIOUS_VERSION_MISMATCH;
            case AMENDMENT_NOT_PENDING -> RouteReassignmentOutcome.AMENDMENT_NOT_PENDING;
        };
    }
}
