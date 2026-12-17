package com.example.cargotracker.quotation.application.internal.commandservices;

import com.example.cargotracker.quotation.application.internal.commands.ApproveQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.ConsultQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.DeclineQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.RequestRouteDesignCommand;
import com.example.cargotracker.quotation.domain.model.aggregates.ConcurrentQuotationUpdateException;
import com.example.cargotracker.quotation.domain.model.aggregates.Quotation;
import com.example.cargotracker.quotation.domain.model.aggregates.QuotationRepository;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequestRepository;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.BusinessOperationRecorder;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 荷主の見積りへの回答と、見積りと経路の承認を受け付ける入力ポート（US-24。荷主担当者が使う）。トランザクションの境界になる。
 * 社内の {@link QuotationCommandService} と分け、照会は必ず荷主企業で絞る（Q-INV-08。Bolt 4 R-02 と同じ考え方）。
 * 1 つのトランザクションでは見積りの集約だけを更新し、輸送要求の経路設計中への変更は DE-16 を受けて別のトランザクションで行う。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない（CargoTrackerApplication）。
 * 組み立ては {@code QuotationConfiguration} が担う。
 */
@Service
public class QuotationResponseService {

    private final TransportRequestRepository transportRequestRepository;
    private final QuotationRepository quotationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final BusinessOperationRecorder recorder;

    public QuotationResponseService(
            TransportRequestRepository transportRequestRepository,
            QuotationRepository quotationRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            BusinessOperationRecorder recorder) {
        this.transportRequestRepository = transportRequestRepository;
        this.quotationRepository = quotationRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.recorder = recorder;
    }

    /**
     * 詳細経路設計へ進むと回答する（提示済み → 詳細設計依頼済み。US-24 AC1、Q-INV-07・09）。回答時刻は Clock から得て、
     * 保存と同じトランザクションで DE-16 を発行する。荷主に提示していない見積り（承認待ち・提示前に置き換えた見積り）は
     * 荷主に見えないため、見つからない扱いにする。
     */
    @Transactional
    public RouteDesignRequestOutcome requestRouteDesign(RequestRouteDesignCommand command) {
        Optional<Quotation> found = transportRequestRepository
                .findByNumber(command.number(), command.shipperCompanyId())
                .flatMap(request ->
                        quotationRepository.findByTransportRequestIdAndNo(request.id(), command.quotationNo()))
                .filter(Quotation::isVisibleToShipper);
        if (found.isEmpty()) {
            return new RouteDesignRequestOutcome.NotFound();
        }
        Quotation quotation = found.get();
        Optional<QuotationRejection> rejection =
                quotation.requestRouteDesign(command.respondent(), new UtcInstant(clock.instant()));
        if (rejection.isPresent()) {
            return new RouteDesignRequestOutcome.Rejected(rejection.get());
        }
        try {
            quotationRepository.update(quotation);
        } catch (ConcurrentQuotationUpdateException _) {
            return new RouteDesignRequestOutcome.Conflict();
        }
        quotation.domainEvents().forEach(eventPublisher::publishEvent);
        quotation.clearDomainEvents();
        return new RouteDesignRequestOutcome.Requested(command.number(), command.quotationNo());
    }

    /**
     * 提示済みの見積りを理由を付けて辞退する（提示済み → 失効。US-24 AC2。W9 の Bolt 46）。辞退時刻は Clock から得る。
     * 見積りを失効として記録し、辞退した事実（DE-17）を保存と同じトランザクションで発行する（輸送要求を辞退で終了にするのは listener）。理由の入力の誤り（空・長すぎる）は何も保存せずに返す。
     * 荷主企業で絞った照会を通し、他社の見積りと荷主に提示していない見積りは見つからない扱いにする（Q-INV-08）。
     */
    @Transactional
    public DeclineOutcome decline(DeclineQuotationCommand command, AuthenticatedActor operator) {
        String reason = command.reason().strip();
        if (reason.isEmpty()) {
            return new DeclineOutcome.InvalidReason("辞退の理由を入力してください");
        }
        if (reason.length() > Quotation.DECLINE_REASON_MAX_LENGTH) {
            return new DeclineOutcome.InvalidReason("辞退の理由は " + Quotation.DECLINE_REASON_MAX_LENGTH + " 文字以内で入力してください");
        }
        Optional<Quotation> found = transportRequestRepository
                .findByNumber(command.number(), command.shipperCompanyId())
                .flatMap(request ->
                        quotationRepository.findByTransportRequestIdAndNo(request.id(), command.quotationNo()))
                .filter(Quotation::isVisibleToShipper);
        if (found.isEmpty()) {
            return new DeclineOutcome.NotFound();
        }
        Quotation quotation = found.get();
        QuotationStatus before = quotation.status();
        UtcInstant declinedAt = new UtcInstant(clock.instant());
        Optional<QuotationRejection> rejection = quotation.decline(command.respondent(), reason, declinedAt);
        if (rejection.isPresent()) {
            return new DeclineOutcome.Rejected(rejection.get());
        }
        try {
            quotationRepository.update(quotation);
        } catch (ConcurrentQuotationUpdateException _) {
            return new DeclineOutcome.Conflict();
        }
        quotation.domainEvents().forEach(eventPublisher::publishEvent);
        quotation.clearDomainEvents();
        recorder.record(new BusinessOperationEntry(
                BusinessOperation.QUOTATION_DECLINED,
                operator,
                command.number().quotationReference(command.quotationNo()),
                command.quotationNo(),
                before.name(),
                quotation.status().name(),
                declinedAt));
        return new DeclineOutcome.Declined(command.number(), command.quotationNo());
    }

    /**
     * 提示済みの見積りの条件を相談する（US-24 AC3。W9 の Bolt 46-1）。見積りの状態は変えず、保存もしない。相談のイベントを発行するだけで、
     * 相談内容を伴う有人案件の起票は追跡のコンテキストが購読して別のトランザクションで行う。荷主企業で絞った照会を通し、他社の見積りと
     * 荷主に提示していない見積りは見つからない扱いにする（Q-INV-08）。
     */
    @Transactional
    public ConsultOutcome consult(ConsultQuotationCommand command) {
        String content = command.content().strip();
        if (content.isEmpty()) {
            return new ConsultOutcome.InvalidContent("相談内容を入力してください");
        }
        if (content.length() > Quotation.CONSULTATION_MAX_LENGTH) {
            return new ConsultOutcome.InvalidContent("相談内容は " + Quotation.CONSULTATION_MAX_LENGTH + " 文字以内で入力してください");
        }
        Optional<TransportRequest> request =
                transportRequestRepository.findByNumber(command.number(), command.shipperCompanyId());
        Optional<Quotation> found = request.flatMap(
                        value -> quotationRepository.findByTransportRequestIdAndNo(value.id(), command.quotationNo()))
                .filter(Quotation::isVisibleToShipper);
        if (found.isEmpty()) {
            return new ConsultOutcome.NotFound();
        }
        Quotation quotation = found.get();
        Optional<QuotationRejection> rejection = quotation.requestConsultation(
                command.requester(),
                content,
                command.shipperCompanyId(),
                command.number().text(),
                new UtcInstant(clock.instant()));
        if (rejection.isPresent()) {
            return new ConsultOutcome.Rejected(rejection.get());
        }
        quotation.domainEvents().forEach(eventPublisher::publishEvent);
        quotation.clearDomainEvents();
        return new ConsultOutcome.Requested(command.number(), command.quotationNo());
    }

    /**
     * 見積りと割り当てた経路を承認する（荷主承認待ち → 承認済み。US-24 AC4・AC5、Q-INV-07・10）。承認時刻は Clock から得て、
     * 保存と同じトランザクションで DE-04 を発行する。荷主企業で絞った照会を通し、他社の見積りは見つからない扱いにする（Q-INV-08）。
     */
    @Transactional
    public ShipperApprovalOutcome approve(ApproveQuotationCommand command, AuthenticatedActor operator) {
        Optional<Quotation> found = transportRequestRepository
                .findByNumber(command.number(), command.shipperCompanyId())
                .flatMap(request ->
                        quotationRepository.findByTransportRequestIdAndNo(request.id(), command.quotationNo()))
                .filter(Quotation::isVisibleToShipper);
        if (found.isEmpty()) {
            return new ShipperApprovalOutcome.NotFound();
        }
        Quotation quotation = found.get();
        QuotationStatus before = quotation.status();
        UtcInstant approvedAt = new UtcInstant(clock.instant());
        Optional<QuotationRejection> rejection = quotation.approveByShipper(command.approver(), approvedAt);
        if (rejection.isPresent()) {
            return new ShipperApprovalOutcome.Rejected(rejection.get());
        }
        try {
            quotationRepository.update(quotation);
        } catch (ConcurrentQuotationUpdateException _) {
            return new ShipperApprovalOutcome.Conflict();
        }
        quotation.domainEvents().forEach(eventPublisher::publishEvent);
        quotation.clearDomainEvents();
        recorder.record(new BusinessOperationEntry(
                BusinessOperation.QUOTATION_APPROVED,
                operator,
                command.number().quotationReference(command.quotationNo()),
                quotation.assignedRoute().orElseThrow().routeVersionNo(),
                before.name(),
                quotation.status().name(),
                approvedAt));
        return new ShipperApprovalOutcome.Approved(command.number(), command.quotationNo());
    }
}
