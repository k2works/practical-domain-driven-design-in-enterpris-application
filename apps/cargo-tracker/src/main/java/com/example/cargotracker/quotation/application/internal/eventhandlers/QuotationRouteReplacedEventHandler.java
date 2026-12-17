package com.example.cargotracker.quotation.application.internal.eventhandlers;

import com.example.cargotracker.quotation.application.internal.QuotationGate;
import com.example.cargotracker.quotation.application.internal.TransportRequestProgression;
import com.example.cargotracker.quotation.domain.events.QuotationRouteReplaced;
import com.example.cargotracker.quotation.domain.model.aggregates.QuotationRepository;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequestRepository;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

/**
 * DE-35 見積りに割り当てた経路版を差し替えた を購読し、輸送要求を予約待ちから荷主承認待ちへ戻す（US-08 AC1、荷主の再承認。Bolt 84-1）。
 * 見積りの保存のコミットの後に、非同期で、新しいトランザクションの中で処理する（2 つの集約を 1 つのトランザクションで更新しない）。
 * 戻し方と届く順の入れ替わりの守りは DE-24（{@link QuotationPresentedForReapprovalEventHandler}）と同じ（ADR-018）: 輸送要求を読んだ後に
 * 見積りを読み、見積りがまだ荷主承認待ちのときだけ戻す。承認し直した見積りの DE-04 が進めるので、すでに承認済みなら何もしない。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code QuotationConfiguration} が担う。
 */
@Service
public class QuotationRouteReplacedEventHandler {

    private static final Logger LOG = LoggerFactory.getLogger(QuotationRouteReplacedEventHandler.class);

    private final TransportRequestProgression progression;

    public QuotationRouteReplacedEventHandler(
            TransportRequestRepository repository, QuotationRepository quotationRepository) {
        this.progression = new TransportRequestProgression(
                        repository,
                        LOG,
                        "DE-35",
                        TransportRequestStatus.AWAITING_APPROVAL,
                        "荷主承認待ち",
                        TransportRequest::returnToAwaitingApproval)
                .checking(QuotationGate.awaitingReapproval(quotationRepository))
                .reachedWhen(TransportRequest::isAwaitingApproval)
                .writingWhenReached();
    }

    @ApplicationModuleListener
    public void on(QuotationRouteReplaced event) {
        progression.advance(event.transportRequestId(), event.quotationId(), event.transportRequestVersionNo());
    }
}
