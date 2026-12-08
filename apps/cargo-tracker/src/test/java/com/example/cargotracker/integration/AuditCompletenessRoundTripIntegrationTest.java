package com.example.cargotracker.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQuery;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQueryService;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailResult;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditInspection;
import com.example.cargotracker.quotation.application.internal.commands.ApproveQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.ApproveTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.CalculateQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.DeclineQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.PresentQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.RequestRouteDesignCommand;
import com.example.cargotracker.quotation.application.internal.commands.ResubmitTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.SendBackTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.SubmitTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.WithdrawTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commandservices.QuotationCommandService;
import com.example.cargotracker.quotation.application.internal.commandservices.QuotationResponseService;
import com.example.cargotracker.quotation.application.internal.commandservices.SubmissionOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.TransportRequestCommandService;
import com.example.cargotracker.quotation.application.internal.commandservices.TransportRequestReviewService;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffQuotationQueryService;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.routing.application.internal.commands.CalculateCandidatesCommand;
import com.example.cargotracker.routing.application.internal.commands.ConfirmRouteCommand;
import com.example.cargotracker.routing.application.internal.commandservices.RoutingCaseCommandService;
import com.example.cargotracker.routing.application.internal.queryservices.RoutingCaseQueryService;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseRepository;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseSummary;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEvidence;
import com.example.cargotracker.shared.domain.BusinessOperationEvidenceSource;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 監査記録の欠落の点検を PostgreSQL で確かめる（US-17 AC3。Bolt 68-2-1）。見積りと経路の 8 操作を実際のサービスで行い、業務の表の根拠と
 * 監査記録の番号・版がそろうこと（欠落 0 件）と、記録が書かれなかった操作が欠落になることを確かめる。このテストはコミットするため、
 * 自分で作った対象だけを見る。
 */
@SpringBootTest(properties = "cargotracker.audit.completeness-start=2000-01-01T00:00:00Z")
@Import(TestcontainersConfiguration.class)
class AuditCompletenessRoundTripIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final CompanyId SHIPPER = new CompanyId(UUID.randomUUID());
    private static final UserId SHIPPER_USER = new UserId(UUID.randomUUID());
    private static final AuthenticatedActor SHIPPER_ACTOR = AuthenticatedActorFixture.shipper(SHIPPER_USER, SHIPPER);
    private static final AuthenticatedActor SALES =
            AuthenticatedActorFixture.salesHandling(new UserId(UUID.randomUUID()), SHIPPER);
    private static final AuthenticatedActor DESIGNER =
            AuthenticatedActorFixture.routeDesignerHandling(new UserId(UUID.randomUUID()), SHIPPER);

    @Autowired
    TransportRequestCommandService requests;

    @Autowired
    TransportRequestReviewService reviews;

    @Autowired
    QuotationCommandService quotations;

    @Autowired
    QuotationResponseService responses;

    @Autowired
    StaffQuotationQueryService quotationQuery;

    @Autowired
    RoutingCaseQueryService routingQuery;

    @Autowired
    RoutingCaseCommandService routing;

    @Autowired
    RoutingCaseRepository routingCases;

    @Autowired
    AuditTrailQueryService auditTrail;

    @Autowired
    List<BusinessOperationEvidenceSource> evidenceSources;

    @MockitoSpyBean
    AuditRecordRepository auditRecords;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 見積りと経路の8操作は根拠と監査記録がそろい欠落にならない() {
        TransportRequestNumber declined = submitted();
        reviews.sendBack(new SendBackTransportRequestCommand(declined, 1, SALES.userId(), "目的地の確認が必要", ""), SALES);
        requests.resubmit(
                new ResubmitTransportRequestCommand(
                        declined, SHIPPER, SHIPPER_USER, ShipmentTermsFixture.completeInput(), List.of()),
                SHIPPER_ACTOR);
        presented(declined, 2);
        responses.decline(new DeclineQuotationCommand(declined, 1, SHIPPER, SHIPPER_USER, "他社で進める"), SHIPPER_ACTOR);

        TransportRequestNumber withdrawn = submitted();
        requests.withdraw(
                new WithdrawTransportRequestCommand(withdrawn, SHIPPER, SHIPPER_USER, 1, "出荷を取りやめた"), SHIPPER_ACTOR);

        TransportRequestNumber approved = submitted();
        presented(approved, 1);
        RoutingCaseNumber caseNumber = confirmedRoute(approved);
        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(quotationQuery.find(approved, 1, SALES))
                        .hasValueSatisfying(quotation ->
                                assertThat(quotation.status()).isEqualTo(QuotationStatus.AWAITING_SHIPPER_APPROVAL)));
        responses.approve(new ApproveQuotationCommand(approved, 1, SHIPPER, SHIPPER_USER), SHIPPER_ACTOR);

        List<String> targets = List.of(
                declined.text(),
                declined.quotationReference(1),
                withdrawn.text(),
                approved.text(),
                approved.quotationReference(1),
                caseNumber.text());
        assertThat(evidenceOf(targets))
                .extracting(BusinessOperationEvidence::operation)
                .contains(
                        BusinessOperation.TRANSPORT_REQUEST_APPROVED,
                        BusinessOperation.TRANSPORT_REQUEST_SENT_BACK,
                        BusinessOperation.TRANSPORT_REQUEST_REVISED,
                        BusinessOperation.TRANSPORT_REQUEST_WITHDRAWN,
                        BusinessOperation.QUOTATION_PRESENTED,
                        BusinessOperation.QUOTATION_DECLINED,
                        BusinessOperation.QUOTATION_APPROVED,
                        BusinessOperation.ROUTE_CONFIRMED);
        assertThat(inspection("TRANSPORT_REQUEST", declined.text()).gaps()).isEmpty();
        assertThat(inspection("QUOTATION", declined.quotationReference(1)).gaps())
                .isEmpty();
        assertThat(inspection("TRANSPORT_REQUEST", withdrawn.text()).gaps()).isEmpty();
        assertThat(inspection("TRANSPORT_REQUEST", approved.text()).gaps()).isEmpty();
        assertThat(inspection("QUOTATION", approved.quotationReference(1)).gaps())
                .isEmpty();
        assertThat(inspection("ROUTING_CASE", caseNumber.text()).gaps()).isEmpty();
    }

    @Test
    void 監査記録が書かれなかった審査の確定は欠落になる() {
        TransportRequestNumber number = submitted();
        doNothing().when(auditRecords).append(any(AuditRecord.class));

        reviews.approve(new ApproveTransportRequestCommand(number, 1, SALES.userId(), "条件を確認した"), SALES);

        assertThat(inspection("TRANSPORT_REQUEST", number.text()).gaps())
                .singleElement()
                .satisfies(gap -> {
                    assertThat(gap.operation()).isEqualTo(BusinessOperation.TRANSPORT_REQUEST_APPROVED);
                    assertThat(gap.targetVersion()).isEqualTo(1);
                });
    }

    private TransportRequestNumber submitted() {
        return ((SubmissionOutcome.Submitted) requests.submit(
                        new SubmitTransportRequestCommand(SHIPPER, SHIPPER_USER, ShipmentTermsFixture.completeInput())))
                .number();
    }

    private void presented(TransportRequestNumber number, int version) {
        reviews.approve(new ApproveTransportRequestCommand(number, version, SALES.userId(), "条件を確認した"), SALES);
        quotations.calculate(new CalculateQuotationCommand(number, QuotationFixture.completeInput()), SALES);
        quotations.present(new PresentQuotationCommand(number, 1, SALES.userId()), SALES);
    }

    private RoutingCaseNumber confirmedRoute(TransportRequestNumber number) {
        responses.requestRouteDesign(new RequestRouteDesignCommand(number, 1, SHIPPER, SHIPPER_USER));
        RoutingCaseNumber caseNumber = await().atMost(TIMEOUT)
                .until(
                        () -> routingQuery.listCases(DESIGNER).stream()
                                .filter(summary ->
                                        summary.transportRequestNumber().equals(number.text()))
                                .map(RoutingCaseSummary::number)
                                .findFirst(),
                        Optional::isPresent)
                .orElseThrow();
        String voyageNumber = directVoyage();
        routing.calculateCandidates(
                new CalculateCandidatesCommand(caseNumber, aggregateVersion(caseNumber), DESIGNER.userId()), DESIGNER);
        int candidateNo = routingCases.findByNumber(caseNumber).orElseThrow().routeVersion().candidates().stream()
                .filter(candidate -> candidate.legs().size() == 1
                        && candidate.legs().getFirst().voyageNumber().equals(voyageNumber))
                .findFirst()
                .orElseThrow()
                .candidateNo();
        routing.confirm(
                new ConfirmRouteCommand(
                        caseNumber,
                        candidateNo,
                        "直行で期限まで 3 日ある。",
                        aggregateVersion(caseNumber),
                        DESIGNER.userId(),
                        true),
                DESIGNER);
        return caseNumber;
    }

    private long aggregateVersion(RoutingCaseNumber caseNumber) {
        return routingCases.findByNumber(caseNumber).orElseThrow().aggregateVersion();
    }

    private String directVoyage() {
        String voyageNumber = "IT-B68-" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update(
                "INSERT INTO routing.voyage (voyage_number, adopted_info_version, source_kind, source_ref,"
                        + " acquired_at, version, updated_at) VALUES (?, ?, 'MANUAL_ENTRY', 'テスト',"
                        + " CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP)",
                voyageNumber,
                voyageNumber + "@1");
        jdbc.update(
                "INSERT INTO routing.port_call VALUES (?, 1, 'JPTYO', NULL, TIMESTAMP WITH TIME ZONE '2099-10-12 00:00:00+00')",
                voyageNumber);
        jdbc.update(
                "INSERT INTO routing.port_call VALUES (?, 2, 'NLRTM', TIMESTAMP WITH TIME ZONE '2099-10-30 00:00:00+00', NULL)",
                voyageNumber);
        return voyageNumber;
    }

    private List<BusinessOperationEvidence> evidenceOf(List<String> targets) {
        UtcInstant from = new UtcInstant(Instant.now().minus(Duration.ofHours(1)));
        UtcInstant until = new UtcInstant(Instant.now().plus(Duration.ofHours(1)));
        return evidenceSources.stream()
                .flatMap(source -> source.find(from, until).stream())
                .filter(each -> targets.contains(each.targetId()))
                .toList();
    }

    private AuditInspection inspection(String type, String id) {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));
        AuditTrailResult result = auditTrail.search(
                AuthenticatedActorFixture.auditor(new UserId(UUID.randomUUID()), SHIPPER),
                new AuditTrailQuery(today.minusDays(1), today, type, id, 1));
        return ((AuditTrailResult.Found) result).inspection();
    }
}
