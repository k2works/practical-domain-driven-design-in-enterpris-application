package com.example.cargotracker.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.booking.application.internal.commands.ConfirmBookingCommand;
import com.example.cargotracker.booking.application.internal.commandservices.BookingCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.BookingConfirmationOutcome;
import com.example.cargotracker.booking.domain.events.BookingConfirmed;
import com.example.cargotracker.quotation.application.internal.commands.ApproveQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.ApproveTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.CalculateQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.PresentQuotationCommand;
import com.example.cargotracker.quotation.application.internal.commands.RequestRouteDesignCommand;
import com.example.cargotracker.quotation.application.internal.commands.SubmitTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commandservices.QuotationCommandService;
import com.example.cargotracker.quotation.application.internal.commandservices.QuotationResponseService;
import com.example.cargotracker.quotation.application.internal.commandservices.ShipperApprovalOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.SubmissionOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.TransportRequestCommandService;
import com.example.cargotracker.quotation.application.internal.commandservices.TransportRequestReviewService;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffQuotationQueryService;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestLookup;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestQueryService;
import com.example.cargotracker.quotation.domain.events.QuotationApprovedByShipper;
import com.example.cargotracker.quotation.domain.events.QuotationRouteAssigned;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestStatus;
import com.example.cargotracker.routing.application.internal.commands.CalculateCandidatesCommand;
import com.example.cargotracker.routing.application.internal.commands.ConfirmRouteCommand;
import com.example.cargotracker.routing.application.internal.commandservices.CandidateCalculationOutcome;
import com.example.cargotracker.routing.application.internal.commandservices.RouteConfirmationOutcome;
import com.example.cargotracker.routing.application.internal.commandservices.RoutingCaseCommandService;
import com.example.cargotracker.routing.application.internal.queryservices.RoutingCaseQueryService;
import com.example.cargotracker.routing.domain.events.RouteConfirmed;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseRepository;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseSummary;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.CommandId;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.application.internal.eventhandlers.BookingTrackingStartNotificationEventHandler;
import com.example.cargotracker.tracking.application.internal.eventhandlers.TrackingStartEventHandler;
import com.example.cargotracker.tracking.domain.events.TrackingStarted;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.test.util.AopTestUtils;

/**
 * 経路の確定（DE-05）から見積りへの割当て（ADR-014）、輸送要求の荷主承認待ち（DE-21）、荷主の承認と予約待ち（DE-04）、本予約の確定と
 * 輸送要求の予約確定済み（DE-07。Bolt 23）、追跡の開始と予約サガの完了（DE-07・DE-22。Bolt 25）までを、
 * PostgreSQL 18 とイベント発行記録を経た非同期の配信で確かめる（US-24 AC4、R-INV-11。Bolt 20）。
 * このテストはコミットするため、航海は実行ごとに別の航海番号にし、待つ条件はこのテストで提出した輸送要求に限る。
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RouteConfirmedAssignmentIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final UserId STAFF = new UserId(UUID.randomUUID());
    private static final CompanyId SHIPPER_COMPANY = new CompanyId(UUID.randomUUID());
    /** 営業担当者（提出する荷主企業を担当する。Bolt 38f）。 */
    private static final AuthenticatedActor OPERATOR = AuthenticatedActorFixture.salesHandling(STAFF, SHIPPER_COMPANY);

    private static final UserId SHIPPER_USER = new UserId(UUID.randomUUID());
    private static final UserId ROUTE_DESIGNER = new UserId(UUID.randomUUID());
    /** 提出する荷主企業を担当する経路設計者（Bolt 38g）。 */
    private static final AuthenticatedActor DESIGNER =
            AuthenticatedActorFixture.routeDesignerHandling(ROUTE_DESIGNER, SHIPPER_COMPANY);
    /** 本予約を確定する営業担当者（荷主企業を担当する。Bolt 38f2）。 */
    private static final AuthenticatedActor SALES =
            AuthenticatedActorFixture.salesHandling(new UserId(UUID.randomUUID()), SHIPPER_COMPANY);

    @Autowired
    TransportRequestCommandService transportRequestCommandService;

    @Autowired
    TransportRequestReviewService reviewService;

    @Autowired
    QuotationCommandService quotationCommandService;

    @Autowired
    QuotationResponseService quotationResponseService;

    @Autowired
    StaffQuotationQueryService staffQuotationQueryService;

    @Autowired
    StaffTransportRequestQueryService staffTransportRequestQueryService;

    @Autowired
    RoutingCaseQueryService routingCaseQueryService;

    @Autowired
    RoutingCaseCommandService routingCaseCommandService;

    @Autowired
    RoutingCaseRepository routingCaseRepository;

    @Autowired
    CompletedEventPublications completedEventPublications;

    @Autowired
    BookingCommandService bookingCommandService;

    @Autowired
    TrackingStartEventHandler trackingStartEventHandler;

    @Autowired
    BookingTrackingStartNotificationEventHandler bookingTrackingStartNotificationEventHandler;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void 経路を確定すると見積りに割り当てられ荷主が承認すると予約待ちになり本予約を確定すると予約確定済みになる() {
        CompanyId shipper = SHIPPER_COMPANY;
        SubmissionOutcome.Submitted submitted = (SubmissionOutcome.Submitted) transportRequestCommandService.submit(
                new SubmitTransportRequestCommand(shipper, SHIPPER_USER, ShipmentTermsFixture.completeInput()));
        TransportRequestNumber number = submitted.number();
        reviewService.approve(new ApproveTransportRequestCommand(number, 1, STAFF, "根拠"), OPERATOR);
        quotationCommandService.calculate(
                new CalculateQuotationCommand(number, QuotationFixture.completeInput()), OPERATOR);
        quotationCommandService.present(new PresentQuotationCommand(number, 1, STAFF), OPERATOR);
        quotationResponseService.requestRouteDesign(new RequestRouteDesignCommand(number, 1, shipper, SHIPPER_USER));
        RoutingCaseNumber caseNumber = await().atMost(TIMEOUT)
                .until(
                        () -> routingCaseQueryService.listPage(DESIGNER, 1).items().stream()
                                .filter(summary ->
                                        summary.transportRequestNumber().equals(number.text()))
                                .map(RoutingCaseSummary::number)
                                .findFirst(),
                        Optional::isPresent)
                .orElseThrow();
        String voyageNumber = directVoyage();

        assertThat(routingCaseCommandService.calculateCandidates(
                        new CalculateCandidatesCommand(caseNumber, aggregateVersion(caseNumber), ROUTE_DESIGNER),
                        DESIGNER))
                .isInstanceOf(CandidateCalculationOutcome.Calculated.class);
        int candidateNo = candidateOf(caseNumber, voyageNumber);
        assertThat(routingCaseCommandService.confirm(
                        new ConfirmRouteCommand(
                                caseNumber,
                                candidateNo,
                                "直行で期限まで 3 日ある。",
                                aggregateVersion(caseNumber),
                                ROUTE_DESIGNER,
                                true),
                        DESIGNER))
                .isInstanceOf(RouteConfirmationOutcome.Confirmed.class);

        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(staffQuotationQueryService.find(number, 1, OPERATOR))
                        .hasValueSatisfying(quotation -> {
                            assertThat(quotation.status()).isEqualTo(QuotationStatus.AWAITING_SHIPPER_APPROVAL);
                            assertThat(quotation.assignedRoute()).hasValueSatisfying(route -> {
                                assertThat(route.routingCaseNumber()).isEqualTo(caseNumber.text());
                                assertThat(route.routeVersionNo()).isEqualTo(1);
                                assertThat(route.legs())
                                        .singleElement()
                                        .satisfies(leg ->
                                                assertThat(leg.voyageNumber()).isEqualTo(voyageNumber));
                            });
                        }));
        awaitTransportRequestStatus(number, TransportRequestStatus.AWAITING_APPROVAL);

        assertThat(quotationResponseService.approve(
                        new ApproveQuotationCommand(number, 1, shipper, SHIPPER_USER),
                        AuthenticatedActorFixture.shipper(SHIPPER_USER, shipper)))
                .isEqualTo(new ShipperApprovalOutcome.Approved(number, 1));

        awaitTransportRequestStatus(number, TransportRequestStatus.READY_TO_BOOK);
        // DE-05（経路設計の listener）・DE-21・DE-04 の配信は、どれも完了する。発行記録は listener ごとに 1 件なので、DE-21 は見積りの listener と identity の
        // 荷主への通知の listener（Bolt 43-1）の 2 件。DE-04 は見積りの listener と、予約の再承認の割当ての listener（Bolt 100-2）の 2 件で、合わせて 5 件
        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(completedEventPublications.findAll())
                        .filteredOn(publication -> switch (publication.getEvent()) {
                            case RouteConfirmed confirmed ->
                                confirmed
                                        .transportRequestId()
                                        .equals(submitted.transportRequestId().value());
                            case QuotationRouteAssigned assigned ->
                                assigned.transportRequestId()
                                        .equals(submitted.transportRequestId().value());
                            case QuotationApprovedByShipper approved ->
                                approved.transportRequestId()
                                        .equals(submitted.transportRequestId().value());
                            default -> false;
                        })
                        .hasSize(5));

        confirmBookingAndAwaitBooked(number, submitted.transportRequestId().value(), voyageNumber);
    }

    /**
     * 本予約を確定すると、DE-07 の配信が完了して輸送要求は予約確定済みになる（Bolt 23）。追跡が DE-07 を受けて確定した経路版の区間を
     * 予定として採用した追跡記録を作り、DE-22 を受けた別のトランザクションで予約サガが完了になる（ADR-015。Bolt 25）。
     * DE-07・DE-22 を配信し直しても、追跡記録・予定区間・予約サガは変わらない（T-INV-11、仮説 H2）。
     */
    private void confirmBookingAndAwaitBooked(
            TransportRequestNumber number, UUID transportRequestId, String voyageNumber) {
        BookingConfirmationOutcome booked = bookingCommandService.confirm(
                new ConfirmBookingCommand(CommandId.random(), number.text(), 1, SALES, true));
        assertThat(booked).isInstanceOf(BookingConfirmationOutcome.Confirmed.class);
        String trackingNumber =
                ((BookingConfirmationOutcome.Confirmed) booked).trackingNumber().value();
        awaitTransportRequestStatus(number, TransportRequestStatus.BOOKED);
        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(sagaStatus(trackingNumber)).isEqualTo("COMPLETED"));

        BookingConfirmed confirmed = completedEventPublications.findAll().stream()
                .map(EventPublication::getEvent)
                .filter(event -> event instanceof BookingConfirmed bookingConfirmed
                        && bookingConfirmed.transportRequestId().equals(transportRequestId))
                .map(BookingConfirmed.class::cast)
                .findFirst()
                .orElseThrow();
        assertThat(confirmed.shipperCompanyId()).isNotNull();
        assertThat(confirmed.consigneeCompanyId()).isNotNull();
        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(completedEventPublications.findAll())
                        .filteredOn(publication -> publication.getEvent() instanceof TrackingStarted started
                                && started.bookingId().equals(confirmed.bookingId()))
                        .hasSize(1));
        assertThat(jdbc.queryForMap(
                        "SELECT booking_id, shipper_company_id, consignee_company_id, booking_status, current_status,"
                                + " routing_case_number, route_version_no FROM tracking.tracking_record WHERE tracking_number = ?",
                        trackingNumber))
                .containsEntry("booking_id", confirmed.bookingId())
                .containsEntry(
                        "shipper_company_id", confirmed.shipperCompanyId().value())
                .containsEntry(
                        "consignee_company_id", confirmed.consigneeCompanyId().value())
                .containsEntry("booking_status", "CONFIRMED")
                .containsEntry("current_status", "PICKUP_SCHEDULED")
                .containsEntry("routing_case_number", confirmed.routingCaseNumber())
                .containsEntry("route_version_no", 1);
        assertThat(jdbc.queryForList(
                        "SELECT voyage_number FROM tracking.scheduled_leg WHERE tracking_number = ? ORDER BY leg_no",
                        String.class,
                        trackingNumber))
                .containsExactly(voyageNumber);
        long sagaVersion = sagaVersion(trackingNumber);

        TrackingStarted started = completedEventPublications.findAll().stream()
                .map(EventPublication::getEvent)
                .filter(event -> event instanceof TrackingStarted trackingStarted
                        && trackingStarted.bookingId().equals(confirmed.bookingId()))
                .map(TrackingStarted.class::cast)
                .findFirst()
                .orElseThrow();
        // @ApplicationModuleListener は @Async を含むので、代理を通すと別スレッドで動き、下のアサーションが処理を待たない。
        // 再配信は代理を外した本体を同期で呼んで確かめる（Bolt 25 レビュー P-4）
        AopTestUtils.<TrackingStartEventHandler>getUltimateTargetObject(trackingStartEventHandler)
                .on(confirmed);
        AopTestUtils.<BookingTrackingStartNotificationEventHandler>getUltimateTargetObject(
                        bookingTrackingStartNotificationEventHandler)
                .on(started);

        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM tracking.tracking_record WHERE booking_id = ?",
                        Integer.class,
                        confirmed.bookingId()))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM tracking.scheduled_leg WHERE tracking_number = ?",
                        Integer.class,
                        trackingNumber))
                .isEqualTo(1);
        assertThat(sagaStatus(trackingNumber)).isEqualTo("COMPLETED");
        assertThat(sagaVersion(trackingNumber)).isEqualTo(sagaVersion);
    }

    private String sagaStatus(String trackingNumber) {
        return jdbc.queryForObject(
                "SELECT s.status FROM booking.booking_saga s JOIN booking.booking b ON b.id = s.booking_id"
                        + " WHERE b.tracking_number = ?",
                String.class,
                trackingNumber);
    }

    private long sagaVersion(String trackingNumber) {
        return jdbc.queryForObject(
                "SELECT s.version FROM booking.booking_saga s JOIN booking.booking b ON b.id = s.booking_id"
                        + " WHERE b.tracking_number = ?",
                Long.class,
                trackingNumber);
    }

    private void awaitTransportRequestStatus(TransportRequestNumber number, TransportRequestStatus status) {
        await().atMost(TIMEOUT)
                .untilAsserted(() -> assertThat(staffTransportRequestQueryService.findByNumber(number, OPERATOR))
                        .isInstanceOfSatisfying(
                                StaffTransportRequestLookup.Found.class,
                                found -> assertThat(found.request().status()).isEqualTo(status)));
    }

    private long aggregateVersion(RoutingCaseNumber caseNumber) {
        return routingCaseRepository.findByNumber(caseNumber).orElseThrow().aggregateVersion();
    }

    private int candidateOf(RoutingCaseNumber caseNumber, String voyageNumber) {
        return routingCaseRepository.findByNumber(caseNumber).orElseThrow().routeVersion().candidates().stream()
                .filter(candidate -> candidate.legs().size() == 1
                        && candidate.legs().getFirst().voyageNumber().equals(voyageNumber))
                .findFirst()
                .orElseThrow()
                .candidateNo();
    }

    /** 東京からロッテルダムへの直行の航海（希望到着期限 2099-11-02 に間に合う）。実行ごとに別の航海番号にする。 */
    private String directVoyage() {
        String voyageNumber = "IT-B20-" + UUID.randomUUID().toString().substring(0, 8);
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
}
