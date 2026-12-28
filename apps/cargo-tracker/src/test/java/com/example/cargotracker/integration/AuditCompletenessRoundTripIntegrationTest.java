package com.example.cargotracker.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.booking.application.internal.commands.CancelAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.ConfirmAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.ConfirmBookingCommand;
import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCancellationCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCancellationOutcome;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentConfirmationOutcome;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentDecisionOutcome;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequestOutcome;
import com.example.cargotracker.booking.application.internal.commandservices.BookingCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.BookingConfirmationOutcome;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentOutcome;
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
import com.example.cargotracker.quotation.application.internal.commands.RequoteForAmendmentCommand;
import com.example.cargotracker.quotation.application.internal.commands.ResubmitTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.SendBackTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.SubmitTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.WithdrawTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commandservices.QuotationCommandService;
import com.example.cargotracker.quotation.application.internal.commandservices.QuotationResponseService;
import com.example.cargotracker.quotation.application.internal.commandservices.RequotationOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.SubmissionOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.TransportRequestCommandService;
import com.example.cargotracker.quotation.application.internal.commandservices.TransportRequestReviewService;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffQuotationQueryService;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationId;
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
import com.example.cargotracker.shared.domain.CommandId;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.application.internal.commands.RegisterCorrectionCommand;
import com.example.cargotracker.tracking.application.internal.commands.RegisterMilestoneCommand;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionApprovalOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionDismissalOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.CorrectionRegistrationOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.MilestoneAdoptionOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.MilestoneRegistrationOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingRecordCommandService;
import com.example.cargotracker.tracking.domain.model.aggregates.ExternalMilestoneReceipt;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalMilestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.ExternalOrigin;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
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
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 監査記録の欠落の点検を PostgreSQL で確かめる（US-17 AC3。Bolt 68-2-1）。記録する 20 操作を実際のサービスで行い、業務の表の根拠と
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

    private static final AuthenticatedActor MANAGER =
            AuthenticatedActorFixture.trackingManagerHandling(new UserId(UUID.randomUUID()), SHIPPER);
    private static final AuthenticatedActor APPROVER =
            AuthenticatedActorFixture.trackingManagerHandling(new UserId(UUID.randomUUID()), SHIPPER);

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

    @Autowired
    BookingCommandService bookings;

    @Autowired
    BookingRepository bookingRepository;

    @Autowired
    AmendmentCommandService amendments;

    @Autowired
    AmendmentCancellationCommandService amendmentCancellations;

    @Autowired
    TrackingRecordCommandService tracking;

    @Autowired
    TrackingRecordRepository trackingRecords;

    @Autowired
    TransactionTemplate transaction;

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

    @Test
    void 記録するすべての操作に根拠を返す実装がある() {
        assertThat(evidenceSources.stream().flatMap(source -> source.operations().stream()))
                .containsExactlyInAnyOrder(BusinessOperation.values());
    }

    @Test
    void 予約の7操作は根拠と監査記録がそろい欠落にならない() {
        TrackingNumber amended = booked();
        requestAmendment(amended, AmendmentKind.CHANGE);
        decide(amended, 1, false);
        requestAmendment(amended, AmendmentKind.CANCELLATION);
        decide(amended, 2, false);
        requestAmendment(amended, AmendmentKind.CHANGE);
        decide(amended, 3, true);
        TrackingNumber cancelled = booked();
        requestAmendment(cancelled, AmendmentKind.CANCELLATION);
        decide(cancelled, 1, true);

        assertThat(evidenceOf(List.of(amended.value(), cancelled.value())))
                .extracting(BusinessOperationEvidence::operation)
                .contains(
                        BusinessOperation.BOOKING_CONFIRMED,
                        BusinessOperation.BOOKING_CHANGE_REQUESTED,
                        BusinessOperation.BOOKING_CANCELLATION_REQUESTED,
                        BusinessOperation.BOOKING_CHANGE_APPROVED,
                        BusinessOperation.BOOKING_CHANGE_REJECTED,
                        BusinessOperation.BOOKING_CANCELLATION_APPROVED,
                        BusinessOperation.BOOKING_CANCELLATION_REJECTED)
                .hasSize(10);
        assertThat(inspection("BOOKING", amended.value()).gaps()).isEmpty();
        assertThat(inspection("BOOKING", cancelled.value()).gaps()).isEmpty();
    }

    @Test
    void 追跡の5操作は根拠と監査記録がそろい外部原本から届いた実績は根拠にしない() {
        TrackingNumber number = booked();
        register(number);
        receiveExternal(number);
        assertThat(evidenceOf(List.of(number.value())))
                .extracting(BusinessOperationEvidence::operation, BusinessOperationEvidence::targetVersion)
                .containsExactlyInAnyOrder(
                        tuple(BusinessOperation.BOOKING_CONFIRMED, 1),
                        tuple(BusinessOperation.MILESTONE_REGISTERED, 1));

        assertThat(tracking.adoptCandidate(number, 2, trackingVersion(number), MANAGER))
                .isInstanceOf(MilestoneAdoptionOutcome.Adopted.class);
        correct(number, "NLRTM");
        assertThat(tracking.approveCorrection(number, 1, trackingVersion(number), APPROVER))
                .isInstanceOf(CorrectionApprovalOutcome.Approved.class);
        correct(number, "SGSIN");
        assertThat(tracking.dismissCorrection(number, 2, trackingVersion(number), "出典を確かめる", APPROVER))
                .isInstanceOf(CorrectionDismissalOutcome.Dismissed.class);

        assertThat(evidenceOf(List.of(number.value())))
                .extracting(BusinessOperationEvidence::operation)
                .contains(
                        BusinessOperation.MILESTONE_REGISTERED,
                        BusinessOperation.MILESTONE_ADOPTED,
                        BusinessOperation.CORRECTION_REGISTERED,
                        BusinessOperation.CORRECTION_APPROVED,
                        BusinessOperation.CORRECTION_DISMISSED)
                .hasSize(7);
        assertThat(inspection("TRACKING_RECORD", number.value()).gaps()).isEmpty();
    }

    @Test
    void 貨物が動いた後に有人対応へ引き継いだ判断は根拠にしない() {
        TrackingNumber number = booked();
        requestAmendment(number, AmendmentKind.CHANGE);
        register(number);
        await().atMost(TIMEOUT)
                .until(() -> !"BEFORE_PICKUP"
                        .equals(jdbc.queryForObject(
                                "SELECT transport_phase FROM booking.booking WHERE tracking_number = ?",
                                String.class,
                                number.value())));

        amendments.decide(new DecideAmendmentCommand(
                number.value(), 1, bookingVersion(number), true, false, false, "確認した", SALES));

        assertThat(jdbc.queryForObject(
                        "SELECT a.status FROM booking.amendment_request a JOIN booking.booking b ON b.id = a.booking_id"
                                + " WHERE b.tracking_number = ?",
                        String.class,
                        number.value()))
                .isEqualTo("ESCALATED");
        assertThat(evidenceOf(List.of(number.value())))
                .extracting(BusinessOperationEvidence::operation)
                .containsExactlyInAnyOrder(
                        BusinessOperation.BOOKING_CONFIRMED,
                        BusinessOperation.BOOKING_CHANGE_REQUESTED,
                        BusinessOperation.MILESTONE_REGISTERED);
        assertThat(inspection("BOOKING", number.value()).gaps()).isEmpty();
    }

    @Test
    void 予約の変更の確定と取りやめと再見積りの提示は根拠と監査記録がそろい欠落にならない() {
        // 料金に影響する変更を承認し、再見積り（QUOTATION_PRESENTED の版 2）→ 荷主の再承認 → 営業の確定まで通す
        BookedCase confirmedCase = bookedCase();
        TrackingNumber confirmed = confirmedCase.tracking();
        requestAmendment(confirmed, AmendmentKind.CHANGE);
        decideWithPriceImpact(confirmed);
        QuotationId agreed = quotationQuery
                .find(confirmedCase.request(), 1, SALES)
                .orElseThrow()
                .id();
        assertThat(quotations.requoteForAmendment(
                        new RequoteForAmendmentCommand(
                                confirmedCase.request(), agreed, QuotationFixture.completeInput()),
                        SALES))
                .isInstanceOf(RequotationOutcome.Calculated.class);
        awaitQuotation(confirmedCase.request(), 2, QuotationStatus.AWAITING_SHIPPER_APPROVAL);
        responses.approve(
                new ApproveQuotationCommand(confirmedCase.request(), 2, SHIPPER, SHIPPER_USER), SHIPPER_ACTOR);
        await().atMost(TIMEOUT)
                .until(
                        () -> amendments.confirmAmendment(
                                new ConfirmAmendmentCommand(confirmed.value(), bookingVersion(confirmed), SALES)),
                        AmendmentConfirmationOutcome.Confirmed.class::isInstance);

        // 取りやめは、料金の対応が済んでいなくても通る
        TrackingNumber cancelled = booked();
        requestAmendment(cancelled, AmendmentKind.CHANGE);
        decideWithPriceImpact(cancelled);
        assertThat(amendmentCancellations.cancel(
                        new CancelAmendmentCommand(cancelled.value(), bookingVersion(cancelled), SALES)))
                .isInstanceOf(AmendmentCancellationOutcome.Cancelled.class);

        assertThat(evidenceOf(List.of(confirmed.value(), cancelled.value())))
                .extracting(BusinessOperationEvidence::operation)
                .contains(BusinessOperation.BOOKING_AMENDMENT_CONFIRMED, BusinessOperation.BOOKING_AMENDMENT_CANCELLED);
        assertThat(inspection("BOOKING", confirmed.value()).gaps()).isEmpty();
        assertThat(inspection("BOOKING", cancelled.value()).gaps()).isEmpty();
        // 集約の結果（Booking.outcomeOf）と、根拠の SQL（BookingEvidenceMapper.xml）が出す操作が一致する（Bolt 124。F-7）
        assertThat(outcomeOf(confirmed)).isInstanceOf(AmendmentOutcome.Confirmed.class);
        assertThat(evidenceOf(List.of(confirmed.value())))
                .extracting(BusinessOperationEvidence::operation)
                .contains(BusinessOperation.BOOKING_AMENDMENT_CONFIRMED)
                .doesNotContain(BusinessOperation.BOOKING_AMENDMENT_CANCELLED);
        assertThat(outcomeOf(cancelled)).isInstanceOf(AmendmentOutcome.Cancelled.class);
        assertThat(evidenceOf(List.of(cancelled.value())))
                .extracting(BusinessOperationEvidence::operation)
                .contains(BusinessOperation.BOOKING_AMENDMENT_CANCELLED)
                .doesNotContain(BusinessOperation.BOOKING_AMENDMENT_CONFIRMED);
        String requoteReference = confirmedCase.request().quotationReference(2);
        assertThat(evidenceOf(List.of(requoteReference)))
                .extracting(BusinessOperationEvidence::operation, BusinessOperationEvidence::targetVersion)
                .as("再見積りの提示と、荷主の再承認")
                .containsExactlyInAnyOrder(
                        tuple(BusinessOperation.QUOTATION_PRESENTED, 2),
                        tuple(BusinessOperation.QUOTATION_APPROVED, 1));
        assertThat(inspection("QUOTATION", requoteReference).gaps()).isEmpty();
    }

    /** 予約の申請 1 の結果（確定・取りやめ）。集約が予約版から導く。 */
    private AmendmentOutcome outcomeOf(TrackingNumber number) {
        Booking booking = bookingRepository
                .findByTrackingNumber(
                        new com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber(number.value()))
                .orElseThrow();
        return booking.outcomeOf(booking.findAmendmentRequest(1).orElseThrow()).orElseThrow();
    }

    /** 変更の申請（1 件目）を、料金に影響する変更として承認する。予約は変更中になる。 */
    private void decideWithPriceImpact(TrackingNumber number) {
        assertThat(amendments.decide(new DecideAmendmentCommand(
                        number.value(), 1, bookingVersion(number), true, true, false, "確認した", SALES)))
                .isInstanceOf(AmendmentDecisionOutcome.Decided.class);
    }

    private void awaitQuotation(TransportRequestNumber number, int quotationNo, QuotationStatus status) {
        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(quotationQuery.find(number, quotationNo, SALES))
                        .hasValueSatisfying(
                                quotation -> assertThat(quotation.status()).isEqualTo(status)));
    }
    /** 本予約の輸送要求の番号と追跡番号。 */
    private record BookedCase(TransportRequestNumber request, TrackingNumber tracking) {}

    /** 本予約を確定し、追跡記録ができるまで待つ。 */
    private TrackingNumber booked() {
        return bookedCase().tracking();
    }

    private BookedCase bookedCase() {
        TransportRequestNumber number = submitted();
        presented(number, 1);
        confirmedRoute(number);
        awaitQuotation(number, QuotationStatus.AWAITING_SHIPPER_APPROVAL);
        responses.approve(new ApproveQuotationCommand(number, 1, SHIPPER, SHIPPER_USER), SHIPPER_ACTOR);
        BookingConfirmationOutcome outcome = await().atMost(TIMEOUT)
                .until(
                        () -> bookings.confirm(
                                new ConfirmBookingCommand(CommandId.random(), number.text(), 1, SALES, true)),
                        BookingConfirmationOutcome.Confirmed.class::isInstance);
        TrackingNumber trackingNumber = new TrackingNumber(((BookingConfirmationOutcome.Confirmed) outcome)
                .trackingNumber()
                .value());
        await().atMost(TIMEOUT)
                .until(() ->
                        trackingRecords.findByTrackingNumber(trackingNumber).isPresent());
        return new BookedCase(number, trackingNumber);
    }

    private void requestAmendment(TrackingNumber number, AmendmentKind kind) {
        assertThat(amendments.request(new RequestAmendmentCommand(
                        number.value(), bookingVersion(number), kind, "荷主の都合", SHIPPER_ACTOR)))
                .isInstanceOf(AmendmentRequestOutcome.Requested.class);
    }

    private void decide(TrackingNumber number, int requestNo, boolean approve) {
        assertThat(amendments.decide(new DecideAmendmentCommand(
                        number.value(), requestNo, bookingVersion(number), approve, false, false, "確認した", SALES)))
                .isInstanceOf(AmendmentDecisionOutcome.Decided.class);
    }

    private long bookingVersion(TrackingNumber number) {
        return jdbc.queryForObject(
                "SELECT version FROM booking.booking WHERE tracking_number = ?", Long.class, number.value());
    }

    private void register(TrackingNumber number) {
        UtcInstant occurredAt = new UtcInstant(Instant.now().minus(Duration.ofHours(2)));
        assertThat(tracking.registerMilestone(
                        new RegisterMilestoneCommand(
                                number,
                                trackingVersion(number),
                                MilestoneKind.PICKUP,
                                new Location("JPTYO"),
                                occurredAt,
                                new Source(SourceKind.FIELD_RECORD, "F-" + number.value(), occurredAt),
                                MANAGER.userId()),
                        MANAGER))
                .isInstanceOf(MilestoneRegistrationOutcome.Registered.class);
    }

    /** 外部原本から届いた実績（下書き）。配信の受け手と同じく集約に受け取らせて保存する。 */
    private void receiveExternal(TrackingNumber number) {
        UtcInstant occurredAt = new UtcInstant(Instant.now().minus(Duration.ofHours(1)));
        ExternalMilestone external = new ExternalMilestone(
                number,
                MilestoneKind.RECEIPT_AT_ORIGIN,
                new Location("JPTYO"),
                occurredAt,
                new Source(SourceKind.EXTERNAL_RECORD, "E-" + number.value(), occurredAt),
                new ExternalOrigin(UUID.randomUUID(), "MS-B68", occurredAt),
                MANAGER.userId());
        transaction.executeWithoutResult(status ->
                trackingRecords.update(((ExternalMilestoneReceipt.Received) trackingRecords
                                .findByTrackingNumberForUpdate(number)
                                .orElseThrow()
                                .receiveExternalMilestone(external, new UtcInstant(Instant.now())))
                        .trackingRecord()));
    }

    private void correct(TrackingNumber number, String location) {
        assertThat(tracking.registerCorrection(
                        new RegisterCorrectionCommand(
                                number,
                                trackingVersion(number),
                                1,
                                new CorrectedMilestoneValue(
                                        MilestoneKind.PICKUP,
                                        new Location(location),
                                        new UtcInstant(Instant.now().minus(Duration.ofHours(3)))),
                                "場所の誤り"),
                        MANAGER))
                .isInstanceOf(CorrectionRegistrationOutcome.Registered.class);
    }

    private long trackingVersion(TrackingNumber number) {
        return trackingRecords.findByTrackingNumber(number).orElseThrow().aggregateVersion();
    }

    private void awaitQuotation(TransportRequestNumber number, QuotationStatus status) {
        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(quotationQuery.find(number, 1, SALES))
                        .hasValueSatisfying(
                                quotation -> assertThat(quotation.status()).isEqualTo(status)));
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
                        () -> routingQuery.listPage(DESIGNER, 1).items().stream()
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
