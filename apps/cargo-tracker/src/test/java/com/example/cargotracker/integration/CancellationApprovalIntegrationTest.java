package com.example.cargotracker.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentDecisionOutcome;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequestOutcome;
import com.example.cargotracker.booking.application.sagas.BookingSaga;
import com.example.cargotracker.booking.application.sagas.BookingSagaRepository;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingTerms;
import com.example.cargotracker.booking.domain.model.valueobjects.ProcessedCommand;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CommandId;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.Source;
import com.example.cargotracker.shared.domain.SourceKind;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.application.internal.commands.RegisterMilestoneCommand;
import com.example.cargotracker.tracking.application.internal.commandservices.MilestoneRegistrationOutcome;
import com.example.cargotracker.tracking.application.internal.commandservices.TrackingRecordCommandService;
import com.example.cargotracker.tracking.domain.model.TrackingFixture;
import com.example.cargotracker.tracking.domain.model.aggregates.ServiceCaseRepository;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.CaseNumber;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServicePriority;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackedBookingStatus;
import java.time.Instant;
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
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 取消しの承認の保存と、承認に重なる判断・実績の登録の直列化を PostgreSQL で確かめる（US-05 AC5、B-INV-06、ADR-024。Bolt 65）。追跡の
 * 確かめは本番の実装を通す。クラスに {@code @Transactional} を付けず、予約と追跡の記録はテストごとに新しくする。
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CancellationApprovalIntegrationTest {

    private static final long TIMEOUT_SECONDS = 30;
    private static final UUID SALES_USER = UUID.fromString("00000000-0000-0000-0000-000000065201");
    private static final UserId MANAGER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000065202"));
    private static final Random RANDOM = new Random();

    @Autowired
    AmendmentCommandService amendments;

    @Autowired
    BookingRepository bookings;

    @Autowired
    BookingSagaRepository sagas;

    @Autowired
    TrackingRecordRepository trackingRecords;

    @Autowired
    TrackingRecordCommandService tracking;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    ServiceCaseRepository serviceCases;

    @Test
    void 取消しを承認すると判断と取消済みを保存し追跡の予約状態も取消済みになる() {
        Booking booking = requestedCancellation();

        assertThat(approve(booking)).isEqualTo(new AmendmentDecisionOutcome.Decided(BookingStatus.CANCELLED));

        Booking saved = read(booking);
        assertThat(saved.status()).isEqualTo(BookingStatus.CANCELLED);
        AmendmentRequest request = saved.amendmentRequests().getFirst();
        assertThat(request.status()).isEqualTo(AmendmentStatus.APPROVED);
        assertThat(request.decision()).hasValueSatisfying(decision -> {
            assertThat(decision.decidedBy()).isEqualTo(SALES_USER);
            assertThat(decision.note()).isEqualTo("荷主の都合による取消し");
        });
        assertThat(trackingOf(booking).bookingStatus()).isEqualTo(TrackedBookingStatus.CANCELLED);
        // 一覧の読み取りも取消済みを持つ（Bolt 66-1）
        assertThat(bookings.findRecentSummariesByShipper(booking.shipperCompanyId(), 10))
                .singleElement()
                .satisfies(summary -> assertThat(summary.cancelled()).isTrue());
        assertThat(bookings.findRecentSummaries(Set.of(booking.shipperCompanyId()), 10))
                .singleElement()
                .satisfies(summary -> assertThat(summary.cancelled()).isTrue());
        assertThat(trackingRecords.findRecentSummaries(Set.of(booking.shipperCompanyId()), 10))
                .singleElement()
                .satisfies(summary -> assertThat(summary.cancelled()).isTrue());
        assertThat(trackingRecords.findRecentSummariesByShipper(booking.shipperCompanyId(), 10))
                .singleElement()
                .satisfies(summary -> assertThat(summary.cancelled()).isTrue());
    }

    @Test
    void 影響のある変更を承認すると確定していない予約版2と影響を保存し追跡は確定のままにする() {
        Booking booking = requestedAmendment(AmendmentKind.CHANGE);

        assertThat(amendments.decide(new DecideAmendmentCommand(
                        booking.trackingNumber().value(),
                        1,
                        read(booking).aggregateVersion(),
                        true,
                        true,
                        false,
                        "揚地の変更を受ける",
                        actor(SALES_USER, Role.SALES, booking.shipperCompanyId(), Set.of(booking.shipperCompanyId())))))
                .isEqualTo(new AmendmentDecisionOutcome.Decided(BookingStatus.AMENDING));

        Booking saved = read(booking);
        assertThat(saved.status()).isEqualTo(BookingStatus.AMENDING);
        assertThat(saved.versions()).hasSize(2);
        // 時刻は DB でマイクロ秒に切られるので、版の番号と内容で比べる
        assertThat(saved.agreedVersion().versionNo()).isEqualTo(1);
        assertThat(saved.agreedVersion().terms())
                .isEqualTo(booking.currentVersion().terms());
        assertThat(saved.currentVersion().agreed()).isFalse();
        assertThat(saved.currentVersion().terms())
                .isEqualTo(booking.currentVersion().terms());
        assertThat(saved.amendmentRequests().getFirst().decision())
                .hasValueSatisfying(decision -> assertThat(decision.impact()).hasValueSatisfying(impact -> {
                    assertThat(impact.priceAffected()).isTrue();
                    assertThat(impact.routeAffected()).isFalse();
                }));
        assertThat(trackingOf(booking).bookingStatus()).isEqualTo(TrackedBookingStatus.CONFIRMED);
        // 版 2 があっても一覧は最初の確定の時刻で出る
        assertThat(bookings.findRecentSummariesByShipper(booking.shipperCompanyId(), 10))
                .singleElement()
                .satisfies(summary -> assertThat(summary.amendmentPending()).isFalse());
    }

    @Test
    void コミットの前の承認に重なる二つ目の判断は待ってから判断が済んでいると断られる() throws Exception {
        Booking booking = requestedCancellation();

        Object second = whileUncommitted(() -> approve(booking), () -> reject(booking));

        assertThat(second).isEqualTo(new AmendmentDecisionOutcome.Rejected(AmendmentDecisionRejection.ALREADY_DECIDED));
        assertThat(read(booking).status()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void コミットの前の承認に重なる集荷の実績の登録は待ってから競合になり実績は残らない() throws Exception {
        Booking booking = requestedCancellation();

        Object registration = whileUncommitted(() -> approve(booking), () -> registerPickup(booking));

        assertThat(registration).isInstanceOf(MilestoneRegistrationOutcome.Conflict.class);
        assertThat(trackingOf(booking).milestones()).isEmpty();
        assertThat(registerPickup(booking)).isInstanceOf(MilestoneRegistrationOutcome.Rejected.class);
    }

    @Test
    void コミットの前の集荷の実績の登録に重なる承認は待ってから承認せず有人案件へ引き継ぐ() throws Exception {
        Booking booking = requestedCancellation();

        Object approval = whileUncommitted(() -> registerPickup(booking), () -> approve(booking));

        assertThat(approval).isInstanceOf(AmendmentDecisionOutcome.HandedOver.class);
        assertHandedOver(booking);
        assertThat(trackingOf(booking).bookingStatus()).isEqualTo(TrackedBookingStatus.CONFIRMED);
    }

    /** 申請の経路も追跡の行を押さえて確かめる（US-05 AC6 の申請の時点。Bolt 69 の週全体レビュー）。 */
    @Test
    void コミットの前の集荷の実績の登録に重なる申請は待ってから有人案件へ引き継ぐ() throws Exception {
        Booking booking = startedBooking();

        Object requested =
                whileUncommitted(() -> registerPickup(booking), () -> request(booking, AmendmentKind.CANCELLATION));

        assertThat(requested).isInstanceOf(AmendmentRequestOutcome.HandedOver.class);
        assertHandedOver(booking);
    }

    @Test
    void 古い版を指定した承認は何も書かず追跡も確定のままにする() {
        Booking booking = requestedCancellation();
        Booking before = read(booking);

        assertThat(amendments.decide(new DecideAmendmentCommand(
                        booking.trackingNumber().value(),
                        1,
                        before.aggregateVersion() - 1,
                        true,
                        "荷主の都合による取消し",
                        actor(SALES_USER, Role.SALES, booking.shipperCompanyId(), Set.of(booking.shipperCompanyId())))))
                .isEqualTo(new AmendmentDecisionOutcome.Rejected(AmendmentDecisionRejection.STALE_VERSION));

        Booking after = read(booking);
        assertThat(after.aggregateVersion()).isEqualTo(before.aggregateVersion());
        assertThat(after.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(after.amendmentRequests().getFirst().status()).isEqualTo(AmendmentStatus.PENDING);
        assertThat(trackingOf(booking).bookingStatus()).isEqualTo(TrackedBookingStatus.CONFIRMED);
    }

    @Test
    void 承認待ちの申請は集荷の実績の登録の通知で予約が輸送中になるときに引き継ぐ() throws Exception {
        Booking booking = requestedCancellation();

        assertThat(registerPickup(booking)).isInstanceOf(MilestoneRegistrationOutcome.Registered.class);

        // 通知はコミットの後に別のスレッドで届く
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
        while (read(booking).status() != BookingStatus.IN_TRANSIT && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(100);
        }
        assertThat(read(booking).status()).isEqualTo(BookingStatus.IN_TRANSIT);
        assertHandedOver(booking);
    }

    private void assertHandedOver(Booking booking) {
        AmendmentRequest request = read(booking).amendmentRequests().getFirst();
        assertThat(request.status()).isEqualTo(AmendmentStatus.ESCALATED);
        assertThat(request.handover())
                .hasValueSatisfying(handover -> assertThat(
                                serviceCases.findByNumber(new CaseNumber(handover.caseNumber())))
                        .hasValueSatisfying(serviceCase -> {
                            assertThat(serviceCase.bookingId())
                                    .contains(booking.id().value());
                            assertThat(serviceCase.priority()).isEqualTo(ServicePriority.HIGH);
                        }));
    }

    /**
     * {@code first} を実行してコミットせずに止め、その間に別のスレッドで {@code second} を始める。待たされることを確かめてから先を
     * コミットし、{@code second} の結果を返す。
     */
    private Object whileUncommitted(Supplier<Object> first, Supplier<Object> second) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> holding = executor.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                first.get();
                done.countDown();
                awaitQuietly(release);
            }));
            assertThat(done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            Future<Object> waiting = executor.submit(second::get);
            assertThatThrownBy(() -> waiting.get(2, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            release.countDown();
            holding.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return waiting.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private AmendmentDecisionOutcome approve(Booking booking) {
        return decide(booking, true, "荷主の都合による取消し");
    }

    private AmendmentDecisionOutcome reject(Booking booking) {
        return decide(booking, false, "手配が済んでいる");
    }

    private AmendmentDecisionOutcome decide(Booking booking, boolean approve, String note) {
        return amendments.decide(new DecideAmendmentCommand(
                booking.trackingNumber().value(),
                1,
                read(booking).aggregateVersion(),
                approve,
                note,
                actor(SALES_USER, Role.SALES, booking.shipperCompanyId(), Set.of(booking.shipperCompanyId()))));
    }

    private MilestoneRegistrationOutcome registerPickup(Booking booking) {
        UtcInstant occurredAt = new UtcInstant(Instant.now().minusSeconds(3600));
        return tracking.registerMilestone(
                new RegisterMilestoneCommand(
                        trackingNumberOf(booking),
                        0,
                        MilestoneKind.PICKUP,
                        new Location("JPTYO"),
                        occurredAt,
                        new Source(SourceKind.FIELD_RECORD, "F-65", occurredAt),
                        MANAGER),
                actor(
                        MANAGER.value(),
                        Role.TRACKING_MANAGER,
                        booking.shipperCompanyId(),
                        Set.of(booking.shipperCompanyId())));
    }

    private static com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber trackingNumberOf(
            Booking booking) {
        return new com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber(
                booking.trackingNumber().value());
    }

    private TrackingRecord trackingOf(Booking booking) {
        return trackingRecords.findByTrackingNumber(trackingNumberOf(booking)).orElseThrow();
    }

    private Booking read(Booking booking) {
        return bookings.findByTrackingNumber(booking.trackingNumber()).orElseThrow();
    }

    private Booking requestedCancellation() {
        return requestedAmendment(AmendmentKind.CANCELLATION);
    }

    /** 追跡が始まっていて、申請が承認待ちの予約。テストごとに新しい。 */
    private Booking requestedAmendment(AmendmentKind kind) {
        Booking booking = startedBooking();
        assertThat(request(booking, kind)).isNotNull();
        return booking;
    }

    private AmendmentRequestOutcome request(Booking booking, AmendmentKind kind) {
        return amendments.request(new RequestAmendmentCommand(
                booking.trackingNumber().value(),
                read(booking).aggregateVersion(),
                kind,
                "出荷を取りやめた",
                actor(UUID.randomUUID(), Role.SHIPPER, booking.shipperCompanyId(), Set.of())));
    }

    /** 追跡が始まった、申請のない予約。テストごとに新しい。 */
    private Booking startedBooking() {
        BookingTerms base = BookingFixture.terms();
        CompanyId shipper = new CompanyId(UUID.randomUUID());
        BookingTerms terms = new BookingTerms(
                UUID.randomUUID(),
                base.transportRequestVersionNo(),
                "TR-2085-" + (100000 + RANDOM.nextInt(900000)),
                UUID.randomUUID(),
                1,
                shipper,
                base.consigneeCompanyId(),
                base.routingCaseNumber(),
                base.routeVersionNo(),
                base.cargoCategory(),
                base.cargoSummary(),
                base.shipperApproverId());
        UtcInstant confirmedAt = new UtcInstant(Instant.now().minusSeconds(86_400));
        Booking booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        terms,
                        TrackingNumber.generate(RANDOM),
                        SALES_USER,
                        confirmedAt)
                .booking();
        transactionTemplate.executeWithoutResult(status -> {
            bookings.save(
                    booking,
                    SALES_USER,
                    new ProcessedCommand(
                            CommandId.random(), "hash", booking.id(), booking.trackingNumber(), confirmedAt));
            sagas.save(BookingSaga.start(booking.id(), booking.trackingNumber(), confirmedAt)
                    .complete());
            trackingRecords.save(TrackingRecord.start(
                            trackingNumberOf(booking),
                            booking.id().value(),
                            shipper,
                            base.consigneeCompanyId(),
                            TrackingFixture.schedule(),
                            confirmedAt)
                    .trackingRecord());
        });
        return booking;
    }

    private static AuthenticatedActor actor(UUID userId, Role role, CompanyId company, Set<CompanyId> assigned) {
        return new AuthenticatedActor(new UserId(userId), company, Set.of(role), "担当", "会社", assigned);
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
