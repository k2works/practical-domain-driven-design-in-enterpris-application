package com.example.cargotracker.acceptance;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.acceptance.InMemoryBookingSagaRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryAdoptedValueRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryDataSourceRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryExternalPayloadStorage;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryExternalRecordRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryIngestionRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryManualEntryRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryOutageRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryReceivedRecordRepository;
import com.example.cargotracker.externaldata.domain.model.aggregates.InMemoryRecoveryReconciliationRepository;
import com.example.cargotracker.identity.acceptance.InMemoryAccessGrantRepository;
import com.example.cargotracker.identity.acceptance.InMemoryAuditRecordRepository;
import com.example.cargotracker.identity.acceptance.InMemoryKpiObservationRepository;
import com.example.cargotracker.quotation.acceptance.InMemoryQuotationRepository;
import com.example.cargotracker.quotation.acceptance.InMemoryRequiredDocumentStorage;
import com.example.cargotracker.quotation.acceptance.InMemoryTransportRequestNumberIssuer;
import com.example.cargotracker.quotation.acceptance.InMemoryTransportRequestRepository;
import com.example.cargotracker.routing.acceptance.InMemoryConnectionRuleRepository;
import com.example.cargotracker.routing.acceptance.InMemoryRoutingCaseNumberIssuer;
import com.example.cargotracker.routing.acceptance.InMemoryRoutingCaseRepository;
import com.example.cargotracker.routing.acceptance.InMemoryVoyageRepository;
import com.example.cargotracker.shared.acceptance.DeferredEventDelivery;
import com.example.cargotracker.shared.acceptance.MutableClock;
import com.example.cargotracker.tracking.acceptance.InMemoryRejectedMilestoneRepository;
import com.example.cargotracker.tracking.acceptance.InMemoryTrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.aggregates.InMemoryServiceCaseRepository;
import io.cucumber.java.Before;
import java.time.Instant;

/**
 * シナリオごとに時刻・メモリ上のリポジトリ・採番・書類の保存・ためたイベントを初期化し、シナリオの順序に依存しないようにする。
 */
public class ScenarioReset {

    private final MutableClock clock;
    private final InMemoryTransportRequestRepository transportRequestRepository;
    private final InMemoryTransportRequestNumberIssuer transportRequestNumberIssuer;
    private final InMemoryKpiObservationRepository kpiObservationRepository;
    private final InMemoryAccessGrantRepository accessGrantRepository;
    private final InMemoryAuditRecordRepository auditRecordRepository;
    private final DeferredEventDelivery delivery;
    private final InMemoryRequiredDocumentStorage documentStorage;
    private final InMemoryQuotationRepository quotationRepository;
    private final InMemoryRoutingCaseRepository routingCaseRepository;
    private final InMemoryRoutingCaseNumberIssuer routingCaseNumberIssuer;
    private final InMemoryVoyageRepository voyageRepository;
    private final InMemoryConnectionRuleRepository connectionRuleRepository;
    private final InMemoryBookingRepository bookingRepository;
    private final InMemoryBookingSagaRepository bookingSagaRepository;
    private final InMemoryTrackingRecordRepository trackingRecordRepository;
    private final InMemoryRejectedMilestoneRepository rejectedMilestoneRepository;
    private final InMemoryDataSourceRepository dataSourceRepository;
    private final InMemoryIngestionRepository ingestionRepository;
    private final InMemoryExternalRecordRepository externalRecordRepository;
    private final InMemoryReceivedRecordRepository receivedRecordRepository;
    private final InMemoryAdoptedValueRepository adoptedValueRepository;
    private final InMemoryExternalPayloadStorage externalPayloadStorage;
    private final InMemoryServiceCaseRepository serviceCaseRepository;
    private final InMemoryOutageRepository outageRepository;
    private final InMemoryManualEntryRepository manualEntryRepository;
    private final InMemoryRecoveryReconciliationRepository recoveryReconciliationRepository;

    public ScenarioReset(
            MutableClock clock,
            InMemoryTransportRequestRepository transportRequestRepository,
            InMemoryTransportRequestNumberIssuer transportRequestNumberIssuer,
            InMemoryKpiObservationRepository kpiObservationRepository,
            InMemoryAccessGrantRepository accessGrantRepository,
            InMemoryAuditRecordRepository auditRecordRepository,
            DeferredEventDelivery delivery,
            InMemoryRequiredDocumentStorage documentStorage,
            InMemoryQuotationRepository quotationRepository,
            InMemoryRoutingCaseRepository routingCaseRepository,
            InMemoryRoutingCaseNumberIssuer routingCaseNumberIssuer,
            InMemoryVoyageRepository voyageRepository,
            InMemoryConnectionRuleRepository connectionRuleRepository,
            InMemoryBookingRepository bookingRepository,
            InMemoryBookingSagaRepository bookingSagaRepository,
            InMemoryTrackingRecordRepository trackingRecordRepository,
            InMemoryRejectedMilestoneRepository rejectedMilestoneRepository,
            InMemoryDataSourceRepository dataSourceRepository,
            InMemoryIngestionRepository ingestionRepository,
            InMemoryExternalRecordRepository externalRecordRepository,
            InMemoryReceivedRecordRepository receivedRecordRepository,
            InMemoryAdoptedValueRepository adoptedValueRepository,
            InMemoryExternalPayloadStorage externalPayloadStorage,
            InMemoryServiceCaseRepository serviceCaseRepository,
            InMemoryOutageRepository outageRepository,
            InMemoryManualEntryRepository manualEntryRepository,
            InMemoryRecoveryReconciliationRepository recoveryReconciliationRepository) {
        this.clock = clock;
        this.transportRequestRepository = transportRequestRepository;
        this.transportRequestNumberIssuer = transportRequestNumberIssuer;
        this.kpiObservationRepository = kpiObservationRepository;
        this.accessGrantRepository = accessGrantRepository;
        this.auditRecordRepository = auditRecordRepository;
        this.delivery = delivery;
        this.documentStorage = documentStorage;
        this.quotationRepository = quotationRepository;
        this.routingCaseRepository = routingCaseRepository;
        this.routingCaseNumberIssuer = routingCaseNumberIssuer;
        this.voyageRepository = voyageRepository;
        this.connectionRuleRepository = connectionRuleRepository;
        this.bookingRepository = bookingRepository;
        this.bookingSagaRepository = bookingSagaRepository;
        this.trackingRecordRepository = trackingRecordRepository;
        this.rejectedMilestoneRepository = rejectedMilestoneRepository;
        this.dataSourceRepository = dataSourceRepository;
        this.ingestionRepository = ingestionRepository;
        this.externalRecordRepository = externalRecordRepository;
        this.receivedRecordRepository = receivedRecordRepository;
        this.adoptedValueRepository = adoptedValueRepository;
        this.externalPayloadStorage = externalPayloadStorage;
        this.serviceCaseRepository = serviceCaseRepository;
        this.outageRepository = outageRepository;
        this.manualEntryRepository = manualEntryRepository;
        this.recoveryReconciliationRepository = recoveryReconciliationRepository;
    }

    @Before
    public void reset() {
        clock.setInstant(Instant.EPOCH);
        transportRequestRepository.clear();
        transportRequestNumberIssuer.clear();
        kpiObservationRepository.clear();
        accessGrantRepository.clear();
        auditRecordRepository.clear();
        delivery.clear();
        documentStorage.clear();
        quotationRepository.clear();
        routingCaseRepository.clear();
        routingCaseNumberIssuer.clear();
        voyageRepository.clear();
        connectionRuleRepository.clear();
        bookingRepository.clear();
        bookingSagaRepository.clear();
        trackingRecordRepository.clear();
        rejectedMilestoneRepository.clear();
        dataSourceRepository.clear();
        ingestionRepository.clear();
        externalRecordRepository.clear();
        receivedRecordRepository.clear();
        adoptedValueRepository.clear();
        serviceCaseRepository.clear();
        externalPayloadStorage.clear();
        outageRepository.clear();
        manualEntryRepository.clear();
        recoveryReconciliationRepository.clear();
    }
}
