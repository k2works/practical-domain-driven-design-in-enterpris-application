package com.example.cargotracker.quotation.application.internal.commandservices;

import com.example.cargotracker.quotation.domain.model.aggregates.Quotation;
import com.example.cargotracker.quotation.domain.model.aggregates.QuotationRepository;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequestRepository;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRoute;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
import com.example.cargotracker.quotation.domain.model.valueobjects.RouteReplacementResult;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestStatus;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 経路の差し替えの入力ポート。見積りの公開 API のアダプター（{@code interfaces.api.internal}）が、依頼を割り当てた経路に変えて委ねる。
 *
 * <p>見積りの公開 API の経路の差し替えの実装（US-08 AC1。Bolt 84-1）。経路設計の DE-34 の listener のトランザクションの中で見積りの
 * 集約だけを更新し、DE-35 を発行する。輸送要求の荷主承認待ちへの変更は DE-35 を受けて別のトランザクションで行う。輸送要求の予約が
 * 確定していれば荷主の承認と状態を残して経路版だけ差し替える（予約の経路版の更新は予約の公開 API。Bolt 84-2）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code QuotationConfiguration} が担う。
 */
@Service
public class RouteReplacementService {

    private final QuotationRepository quotationRepository;
    private final TransportRequestRepository transportRequests;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public RouteReplacementService(
            QuotationRepository quotationRepository,
            TransportRequestRepository transportRequests,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.quotationRepository = quotationRepository;
        this.transportRequests = transportRequests;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * 依頼元の見積りに割り当てた経路版を差し替える。
     *
     * @param quotationId 依頼元の見積り ID
     * @param route 差し替える新しい経路
     * @param previousRouteVersionNo 差し替え前の経路版番号
     * @return 差し替えの結果。見積りが見つからなければ空
     */
    @Transactional
    public Optional<RouteReplacementResult> reassign(
            UUID quotationId, AssignedRoute route, int previousRouteVersionNo) {
        Optional<Quotation> found = quotationRepository.findById(new QuotationId(quotationId));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Quotation quotation = found.get();
        if (booked(quotation)) {
            return Optional.of(reassignBooked(quotation, route, previousRouteVersionNo));
        }
        RouteReplacementResult result =
                quotation.replaceRoute(route, previousRouteVersionNo, new UtcInstant(clock.instant()));
        if (result == RouteReplacementResult.REPLACED) {
            // 競合（ConcurrentQuotationUpdateException）は listener のトランザクションごと戻し、DE-34 の再配信でやり直す
            quotationRepository.update(quotation);
            quotation.domainEvents().forEach(eventPublisher::publishEvent);
            quotation.clearDomainEvents();
        }
        return Optional.of(result);
    }

    /** 予約確定済みの見積りは、荷主の承認と状態を残して経路版だけ差し替える（Bolt 84-2 の計画 CP-842-3。DE-35 は出さない）。 */
    private RouteReplacementResult reassignBooked(
            Quotation quotation, AssignedRoute route, int previousRouteVersionNo) {
        RouteReplacementResult result = quotation.replaceBookedRoute(route, previousRouteVersionNo);
        if (result == RouteReplacementResult.REPLACED) {
            quotationRepository.update(quotation);
        }
        return result;
    }

    private boolean booked(Quotation quotation) {
        return transportRequests
                .findById(quotation.transportRequestId())
                .map(request -> request.status() == TransportRequestStatus.BOOKED)
                .orElse(false);
    }
}
