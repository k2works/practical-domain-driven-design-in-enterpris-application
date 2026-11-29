package com.example.cargotracker.booking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequestOutcome;
import com.example.cargotracker.booking.application.internal.commandservices.TransportPhaseCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.TransportPhaseOutcome;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingCargoMovements;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingSummary;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingTerms;
import com.example.cargotracker.booking.domain.model.valueobjects.ProcessedCommand;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.booking.interfaces.api.CargoCancellationReceipt;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CommandId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 変更・取消申請の永続化と、申請に重なる操作の直列化を PostgreSQL で確かめる（US-05 AC3、B-INV-13。Bolt 64）。テストの間でデータを
 * 共有しないよう、クラスに {@code @Transactional} を付けず、予約はテストごとに新しくする。
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AmendmentRequestPersistenceIntegrationTest {

    private static final long TIMEOUT_SECONDS = 30;
    private static final Instant NOW = Instant.parse("2084-01-05T03:00:00Z");

    @Autowired
    MyBatisBookingRepository repository;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    MyBatisBookingSagaRepository sagaRepository;

    private final Random random = new Random();

    @Test
    void 申請を保存すると読み直せて予約の版が進み状態と予約版は変わらない() {
        Booking saved = savedBooking();
        AmendmentRequestResult.Accepted accepted = accepted(saved);

        transactionTemplate.executeWithoutResult(
                status -> repository.saveAmendmentRequest(accepted.booking(), accepted.request(), UUID.randomUUID()));

        Booking read = read(saved);
        assertThat(read.amendmentRequests()).containsExactly(accepted.request());
        assertThat(read.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(read.versions()).isEqualTo(saved.versions());
        assertThat(read.aggregateVersion()).isEqualTo(saved.aggregateVersion() + 1);
    }

    @Test
    void 一覧の要約は承認待ちの申請の有無を持つ() {
        Booking saved = savedBooking();
        assertThat(summaryOf(saved).amendmentPending()).isFalse();
        AmendmentRequestResult.Accepted accepted = accepted(saved);

        transactionTemplate.executeWithoutResult(
                status -> repository.saveAmendmentRequest(accepted.booking(), accepted.request(), UUID.randomUUID()));

        assertThat(summaryOf(saved).amendmentPending()).isTrue();
    }

    private BookingSummary summaryOf(Booking booking) {
        return repository.findRecentSummaries(Set.of(booking.shipperCompanyId()), 1000).stream()
                .filter(summary -> summary.bookingId().equals(booking.id()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void 古い版の予約への申請の保存は競合になり申請は残らない() {
        Booking saved = savedBooking();
        AmendmentRequestResult.Accepted accepted = accepted(saved);
        transactionTemplate.executeWithoutResult(
                status -> repository.saveAmendmentRequest(accepted.booking(), accepted.request(), UUID.randomUUID()));
        AmendmentRequestResult.Accepted stale = accepted(saved);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(
                        status -> repository.saveAmendmentRequest(stale.booking(), stale.request(), UUID.randomUUID())))
                .isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(read(saved).amendmentRequests()).hasSize(1);
    }

    @Test
    void コミットの前の申請に重なる二つ目の申請は待ってから承認待ちがあると断られる() throws Exception {
        Booking saved = savedBooking();

        Object second = whileRequestUncommitted(saved, () -> request(saved));

        assertThat(second).isEqualTo(new AmendmentRequestOutcome.Rejected(AmendmentRejection.ALREADY_PENDING));
        assertThat(read(saved).amendmentRequests()).hasSize(1);
    }

    @Test
    void コミットの前の申請に重なる集荷の通知は待ってから記録され申請も残る() throws Exception {
        Booking saved = savedBooking();
        TransportPhaseCommandService phases = new TransportPhaseCommandService(repository);

        Object pickup = whileRequestUncommitted(
                saved,
                () -> phases.recordPickup(
                        saved.id(), UUID.randomUUID(), saved.trackingNumber().value(), 1));

        assertThat(pickup).isEqualTo(TransportPhaseOutcome.RECORDED);
        Booking read = read(saved);
        assertThat(read.status()).isEqualTo(BookingStatus.IN_TRANSIT);
        assertThat(read.amendmentRequests())
                .singleElement()
                .satisfies(found -> assertThat(found.status()).isEqualTo(AmendmentStatus.PENDING));
    }

    /** 申請を保存してコミットせずに止め、その間に別のトランザクションで {@code other} を始める。待たされることを確かめてから進める。 */
    private Object whileRequestUncommitted(Booking booking, Supplier<Object> other) throws Exception {
        CountDownLatch requested = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                assertThat(service().request(command(booking))).isEqualTo(new AmendmentRequestOutcome.Requested(1));
                requested.countDown();
                awaitQuietly(release);
            }));
            assertThat(requested.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            Future<Object> second = executor.submit(() -> transactionTemplate.execute(status -> other.get()));
            assertThatThrownBy(() -> second.get(2, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            release.countDown();
            first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private Object request(Booking booking) {
        return service().request(command(booking));
    }

    private AmendmentCommandService service() {
        return new AmendmentCommandService(
                repository,
                sagaRepository,
                new TrackingCargoMovements(request -> new CargoCancellationReceipt.Cancelled()),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static RequestAmendmentCommand command(Booking booking) {
        return new RequestAmendmentCommand(
                booking.trackingNumber().value(),
                AmendmentKind.CHANGE,
                "出荷の予定が変わった",
                new AuthenticatedActor(
                        new UserId(UUID.randomUUID()), booking.shipperCompanyId(), Set.of(Role.SHIPPER), "担当", "荷主"));
    }

    private static AmendmentRequestResult.Accepted accepted(Booking booking) {
        return (AmendmentRequestResult.Accepted) booking.requestAmendment(
                AmendmentKind.CANCELLATION, "出荷を取りやめた", UUID.randomUUID(), new UtcInstant(NOW));
    }

    private Booking read(Booking booking) {
        return repository.findByTrackingNumber(booking.trackingNumber()).orElseThrow();
    }

    /** テストごとに新しい予約（2084 年。ほかのテストと重ならない）。 */
    private Booking savedBooking() {
        BookingTerms base = BookingFixture.terms();
        BookingTerms terms = new BookingTerms(
                UUID.randomUUID(),
                base.transportRequestVersionNo(),
                "TR-2084-" + (100000 + random.nextInt(900000)),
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

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            if (!latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("先のトランザクションを進める合図が来ませんでした");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
