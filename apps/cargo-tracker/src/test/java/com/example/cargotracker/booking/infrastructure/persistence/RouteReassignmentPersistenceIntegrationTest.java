package com.example.cargotracker.booking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentCancellationResult;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentConfirmationResult;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.QuotationReassignmentChange;
import com.example.cargotracker.booking.domain.model.aggregates.RouteReassignmentChange;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingTerms;
import com.example.cargotracker.booking.domain.model.valueobjects.ProcessedCommand;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.CommandId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 再設計で確定した新しい経路版の予約への割当て直し（US-08 AC1、B-INV-08。Bolt 84-2）の保存を PostgreSQL で確かめる。新しい予約版（確定済み）の
 * 行を足し、現在の予約版の番号と予約の版を進め、前の予約版と状態は変えない。見積り ID で予約の行を押さえて読む。テストの間でデータを
 * 共有しないよう、クラスに {@code @Transactional} を付けず、予約はテストごとに新しくする（2085 年。ほかのテストと重ならない）。
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RouteReassignmentPersistenceIntegrationTest {

    private static final Instant NOW = Instant.parse("2085-01-05T03:00:00Z");
    private static final UUID DESIGNER = UUID.fromString("00000000-0000-0000-0000-000000000501");

    @Autowired
    MyBatisBookingRepository repository;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MyBatisBookingEvidence evidence;

    private final Random random = new Random();

    @Test
    void 新しい経路版を指す予約版を足すと前の版は残り現在の予約版の番号と予約の版が進み状態は変わらない() {
        Booking saved = savedBooking();
        Booking reassigned = reassigned(saved);

        transactionTemplate.executeWithoutResult(status -> repository.saveRouteReassignment(reassigned, DESIGNER));

        Booking read = repository.findByTrackingNumber(saved.trackingNumber()).orElseThrow();
        assertThat(read.versions()).hasSize(2);
        assertThat(read.versions().getFirst()).isEqualTo(saved.currentVersion());
        assertThat(read.agreedVersion().versionNo()).isEqualTo(2);
        assertThat(read.agreedVersion().terms().routeVersionNo()).isEqualTo(2);
        assertThat(read.agreedVersion().confirmedBy()).isEqualTo(DESIGNER);
        assertThat(read.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(read.aggregateVersion()).isEqualTo(saved.aggregateVersion() + 1);
        assertThat(jdbc.queryForObject(
                        "SELECT current_version_no FROM booking.booking WHERE id = ?",
                        Integer.class,
                        saved.id().value()))
                .isEqualTo(2);
    }

    /**
     * 経路の再設計の確定が確定済みの予約に足す確定した版（前の版が確定済み、見積りは同じで経路版だけが違う）は、変更の確定でも取りやめでもないので、
     * 根拠にしない（Bolt 110-4。レビュー J-10）。根拠の SQL は、確定した版の前の版が確定していない版か、見積りと経路版が同じかで確定と取りやめを
     * 推し量るので、この版が前の確定した版と経路版だけ違うことに依る。経路版が同じ再設計の確定は起きない（集約が断る）。
     */
    @Test
    void 経路の再設計の確定が足す確定した版は変更の確定でも取りやめでもなく根拠にしない() {
        Booking saved = savedBooking();
        Booking reassigned = reassigned(saved);
        transactionTemplate.executeWithoutResult(status -> repository.saveRouteReassignment(reassigned, DESIGNER));

        assertThat(evidence.find(new UtcInstant(NOW.minusSeconds(3600)), new UtcInstant(NOW.plusSeconds(3600))).stream()
                        .filter(each ->
                                each.targetId().equals(saved.trackingNumber().value()))
                        .map(each -> each.operation() + ":" + each.targetVersion()))
                .doesNotContain("BOOKING_AMENDMENT_CONFIRMED:2", "BOOKING_AMENDMENT_CANCELLED:2");
    }

    @Test
    void 古い版の予約への割当ては競合になり予約版は足されない() {
        Booking saved = savedBooking();
        Booking reassigned = reassigned(saved);
        transactionTemplate.executeWithoutResult(status -> repository.saveRouteReassignment(reassigned, DESIGNER));

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(
                        status -> repository.saveRouteReassignment(reassigned, DESIGNER)))
                .isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(repository
                        .findByTrackingNumber(saved.trackingNumber())
                        .orElseThrow()
                        .versions())
                .hasSize(2);
    }

    @Test
    void 見積りIDで予約の行を押さえて読め予約のない見積りは空() {
        Booking saved = savedBooking();
        UUID quotationId = saved.currentVersion().terms().quotationId();

        Optional<Booking> found =
                transactionTemplate.execute(status -> repository.findByQuotationIdForUpdate(quotationId));
        Optional<Booking> none =
                transactionTemplate.execute(status -> repository.findByQuotationIdForUpdate(UUID.randomUUID()));

        assertThat(found).hasValueSatisfying(booking -> assertThat(booking.id()).isEqualTo(saved.id()));
        assertThat(none).isEmpty();
    }

    /**
     * 変更中の予約の通し（Bolt 99-1）: 経路に影響する変更の承認 → 新しい経路版（確定していない版）→ 営業の確定（確定した版）。予約版は追記だけで、
     * 確定していない版の行は更新しない。確定の根拠は、確定していない版の次の確定した版だけが BOOKING_AMENDMENT_CONFIRMED になる。
     */
    @Test
    void 変更中の予約は確定していない版を足し確定した版を足して確定済みに戻り根拠は確定だけを数える() {
        Booking saved = savedBooking();
        Booking requested = ((AmendmentRequestResult.Accepted)
                        saved.requestAmendment(AmendmentKind.CHANGE, "揚地を変えたい", UUID.randomUUID(), new UtcInstant(NOW)))
                .booking();
        transactionTemplate.executeWithoutResult(status -> repository.saveAmendmentRequest(
                requested, requested.findAmendmentRequest(1).orElseThrow(), BookingFixture.SALES));
        Booking decided = ((AmendmentDecisionResult.Decided) repository
                        .findByTrackingNumber(saved.trackingNumber())
                        .orElseThrow()
                        .approveChange(
                                1,
                                BookingFixture.SALES,
                                new UtcInstant(NOW.plusSeconds(60)),
                                "受ける",
                                new AmendmentImpact(false, true)))
                .booking();
        transactionTemplate.executeWithoutResult(status -> repository.saveAmendmentDecision(
                decided, decided.findAmendmentRequest(1).orElseThrow(), BookingFixture.SALES));

        Booking amending =
                repository.findByTrackingNumber(saved.trackingNumber()).orElseThrow();
        Booking assigned = reassigned(amending);
        transactionTemplate.executeWithoutResult(status -> repository.saveRouteReassignment(assigned, DESIGNER));
        Booking readAssigned =
                repository.findByTrackingNumber(saved.trackingNumber()).orElseThrow();
        Booking confirmed = ((AmendmentConfirmationResult.Confirmed)
                        readAssigned.confirmAmendment(BookingFixture.SALES, new UtcInstant(NOW.plusSeconds(120))))
                .booking();
        transactionTemplate.executeWithoutResult(
                status -> repository.saveAmendmentConfirmation(confirmed, BookingFixture.SALES));

        Booking read = repository.findByTrackingNumber(saved.trackingNumber()).orElseThrow();
        assertThat(read.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(read.versions()).hasSize(4);
        assertThat(read.versions().subList(0, 3)).isEqualTo(readAssigned.versions());
        assertThat(read.agreedVersion().versionNo()).isEqualTo(4);
        assertThat(read.agreedVersion().confirmedBy()).isEqualTo(BookingFixture.SALES);
        assertThat(read.agreedVersion().terms().routeVersionNo())
                .isEqualTo(saved.currentVersion().terms().routeVersionNo() + 1);
        assertThat(jdbc.queryForObject(
                        "SELECT current_version_no FROM booking.booking WHERE id = ?",
                        Integer.class,
                        saved.id().value()))
                .isEqualTo(4);
        assertThat(evidence.find(new UtcInstant(NOW.minusSeconds(3600)), new UtcInstant(NOW.plusSeconds(3600))).stream()
                        .filter(each ->
                                each.targetId().equals(saved.trackingNumber().value()))
                        .map(each -> each.operation() + ":" + each.targetVersion()))
                .contains("BOOKING_AMENDMENT_CONFIRMED:4")
                .doesNotContain("BOOKING_AMENDMENT_CONFIRMED:2", "BOOKING_AMENDMENT_CONFIRMED:3");
    }

    /**
     * 料金に影響する変更中の予約の通し（Bolt 100-2）: 変更の承認 → 荷主が再承認した見積りの割当て（確定していない版）→ 営業の確定（確定した版）。
     * 予約版は見積り番号の列を持たないので、見積り ID と荷主承認者の違いで読み戻す。輸送要求 ID・新しい見積り ID のどちらでも、同じ予約の行を押さえて読める。
     */
    @Test
    void 料金に影響する変更中の予約は再承認された見積りを確定していない版で足し確定して確定済みに戻る() {
        Booking saved = savedBooking();
        Booking requested = ((AmendmentRequestResult.Accepted)
                        saved.requestAmendment(AmendmentKind.CHANGE, "料金を変えたい", UUID.randomUUID(), new UtcInstant(NOW)))
                .booking();
        transactionTemplate.executeWithoutResult(status -> repository.saveAmendmentRequest(
                requested, requested.findAmendmentRequest(1).orElseThrow(), BookingFixture.SALES));
        Booking decided = ((AmendmentDecisionResult.Decided) repository
                        .findByTrackingNumber(saved.trackingNumber())
                        .orElseThrow()
                        .approveChange(
                                1,
                                BookingFixture.SALES,
                                new UtcInstant(NOW.plusSeconds(60)),
                                "受ける",
                                new AmendmentImpact(true, false)))
                .booking();
        transactionTemplate.executeWithoutResult(status -> repository.saveAmendmentDecision(
                decided, decided.findAmendmentRequest(1).orElseThrow(), BookingFixture.SALES));
        UUID transportRequestId = saved.currentVersion().terms().transportRequestId();
        UUID newQuotation = UUID.randomUUID();
        UUID newApprover = UUID.randomUUID();

        Booking locked = transactionTemplate
                .execute(status -> repository.findByTransportRequestIdForUpdate(transportRequestId))
                .orElseThrow();
        Booking assigned = ((QuotationReassignmentChange.Changed)
                        locked.assignReapprovedQuotation(newQuotation, newApprover))
                .booking();
        transactionTemplate.executeWithoutResult(status -> repository.saveQuotationReassignment(assigned, newApprover));

        Booking readAssigned =
                repository.findByTrackingNumber(saved.trackingNumber()).orElseThrow();
        assertThat(readAssigned.versions()).hasSize(3);
        assertThat(readAssigned.currentVersion().agreed()).isFalse();
        assertThat(readAssigned.currentVersion().terms().quotationId()).isEqualTo(newQuotation);
        assertThat(readAssigned.currentVersion().terms().shipperApproverId()).isEqualTo(newApprover);
        assertThat(readAssigned.agreedQuotationId()).isEqualTo(saved.agreedQuotationId());
        assertThat(readAssigned.outstandingImpact()).contains(AmendmentImpact.NONE);
        assertThat(transactionTemplate
                        .execute(status -> repository.findByQuotationIdForUpdate(newQuotation))
                        .map(Booking::id))
                .contains(saved.id());
        Optional<Booking> none =
                transactionTemplate.execute(status -> repository.findByTransportRequestIdForUpdate(UUID.randomUUID()));
        assertThat(none).isEmpty();
        // 行を押さえない読み取りの照会（D-200。Bolt 122）
        assertThat(repository.findByTransportRequestId(transportRequestId).map(Booking::id))
                .contains(saved.id());
        assertThat(repository.findByTransportRequestId(UUID.randomUUID())).isEmpty();

        Booking confirmed = ((AmendmentConfirmationResult.Confirmed)
                        readAssigned.confirmAmendment(BookingFixture.SALES, new UtcInstant(NOW.plusSeconds(120))))
                .booking();
        transactionTemplate.executeWithoutResult(
                status -> repository.saveAmendmentConfirmation(confirmed, BookingFixture.SALES));

        Booking read = repository.findByTrackingNumber(saved.trackingNumber()).orElseThrow();
        assertThat(read.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(read.versions()).hasSize(4);
        assertThat(read.agreedQuotationId()).isEqualTo(newQuotation);
        assertThat(read.quotationNo()).as("予約が最初に確定した見積りの番号").isEqualTo(1);
        assertThat(evidence.find(new UtcInstant(NOW.minusSeconds(3600)), new UtcInstant(NOW.plusSeconds(3600))).stream()
                        .filter(each ->
                                each.targetId().equals(saved.trackingNumber().value()))
                        .map(each -> each.operation() + ":" + each.targetVersion()))
                .contains("BOOKING_AMENDMENT_CONFIRMED:4")
                .doesNotContain("BOOKING_AMENDMENT_CONFIRMED:3");
    }

    /**
     * 変更の取りやめ（Bolt 101-1）: 変更の承認 → 荷主が再承認した見積りの割当て（確定していない版）→ 取りやめ（合意の版の写しを確定した版として足す）。
     * 取りやめの版は、見積りと経路版が直前の合意と同じなので、確定の根拠ではなく BOOKING_AMENDMENT_CANCELLED の根拠になる。
     */
    @Test
    void 取りやめた版は確定ではなく取りやめの根拠になり予約は変更前の合意で確定済みに戻る() {
        Booking saved = savedBooking();
        Booking requested = ((AmendmentRequestResult.Accepted)
                        saved.requestAmendment(AmendmentKind.CHANGE, "料金を変えたい", UUID.randomUUID(), new UtcInstant(NOW)))
                .booking();
        transactionTemplate.executeWithoutResult(status -> repository.saveAmendmentRequest(
                requested, requested.findAmendmentRequest(1).orElseThrow(), BookingFixture.SALES));
        Booking decided = ((AmendmentDecisionResult.Decided) repository
                        .findByTrackingNumber(saved.trackingNumber())
                        .orElseThrow()
                        .approveChange(
                                1,
                                BookingFixture.SALES,
                                new UtcInstant(NOW.plusSeconds(60)),
                                "受ける",
                                new AmendmentImpact(true, false)))
                .booking();
        transactionTemplate.executeWithoutResult(status -> repository.saveAmendmentDecision(
                decided, decided.findAmendmentRequest(1).orElseThrow(), BookingFixture.SALES));
        UUID transportRequestId = saved.currentVersion().terms().transportRequestId();
        UUID approver = UUID.randomUUID();
        Booking locked = transactionTemplate
                .execute(status -> repository.findByTransportRequestIdForUpdate(transportRequestId))
                .orElseThrow();
        Booking assigned = ((QuotationReassignmentChange.Changed)
                        locked.assignReapprovedQuotation(UUID.randomUUID(), approver))
                .booking();
        transactionTemplate.executeWithoutResult(status -> repository.saveQuotationReassignment(assigned, approver));

        Booking amending =
                repository.findByTrackingNumber(saved.trackingNumber()).orElseThrow();
        Booking cancelled = ((AmendmentCancellationResult.Cancelled)
                        amending.cancelAmendment(BookingFixture.SALES, new UtcInstant(NOW.plusSeconds(120))))
                .booking();
        transactionTemplate.executeWithoutResult(
                status -> repository.saveAmendmentCancellation(cancelled, BookingFixture.SALES));

        Booking read = repository.findByTrackingNumber(saved.trackingNumber()).orElseThrow();
        assertThat(read.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(read.versions()).hasSize(4);
        assertThat(read.agreedQuotationId()).isEqualTo(saved.agreedQuotationId());
        assertThat(read.agreedVersion().versionNo()).isEqualTo(4);
        assertThat(evidence.find(new UtcInstant(NOW.minusSeconds(3600)), new UtcInstant(NOW.plusSeconds(3600))).stream()
                        .filter(each ->
                                each.targetId().equals(saved.trackingNumber().value()))
                        .map(each -> each.operation() + ":" + each.targetVersion()))
                .contains("BOOKING_AMENDMENT_CANCELLED:4")
                .doesNotContain("BOOKING_AMENDMENT_CONFIRMED:4", "BOOKING_AMENDMENT_CONFIRMED:3");
    }

    private static Booking reassigned(Booking saved) {
        BookingTerms terms = saved.currentVersion().terms();
        return ((RouteReassignmentChange.Changed) saved.reassignRoute(
                        terms.routingCaseNumber(),
                        terms.routeVersionNo(),
                        terms.routeVersionNo() + 1,
                        DESIGNER,
                        new UtcInstant(NOW)))
                .booking();
    }

    private Booking savedBooking() {
        BookingTerms base = BookingFixture.terms();
        BookingTerms terms = new BookingTerms(
                UUID.randomUUID(),
                base.transportRequestVersionNo(),
                "TR-2085-" + (100000 + random.nextInt(900000)),
                UUID.randomUUID(),
                1,
                base.shipperCompanyId(),
                base.consigneeCompanyId(),
                base.routingCaseNumber(),
                base.routeVersionNo(),
                base.cargoCategory(),
                base.cargoSummary(),
                base.shipperApproverId());
        Booking booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        terms,
                        TrackingNumber.generate(random),
                        BookingFixture.SALES,
                        new UtcInstant(NOW.minusSeconds(60)))
                .booking();
        transactionTemplate.executeWithoutResult(status -> repository.save(
                booking,
                BookingFixture.SALES,
                new ProcessedCommand(
                        CommandId.random(), "hash", booking.id(), booking.trackingNumber(), new UtcInstant(NOW))));
        return booking;
    }
}
