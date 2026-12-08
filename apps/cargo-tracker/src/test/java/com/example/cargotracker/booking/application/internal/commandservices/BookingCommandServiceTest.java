package com.example.cargotracker.booking.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.acceptance.InMemoryBookingSagaRepository;
import com.example.cargotracker.booking.application.internal.commands.ConfirmBookingCommand;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationBookability;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationBookingNotifications;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationUnavailability;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.RecordingBookableQuotationQuery;
import com.example.cargotracker.booking.application.sagas.BookingSagaStatus;
import com.example.cargotracker.booking.domain.events.BookingConfirmed;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.DuplicateBookingException;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingCondition;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingTerms;
import com.example.cargotracker.booking.domain.model.valueobjects.ProcessedCommand;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.quotation.interfaces.api.BookableQuotationRequest;
import com.example.cargotracker.quotation.interfaces.api.BookableQuotationResult;
import com.example.cargotracker.quotation.interfaces.api.BookingNotificationReceipt;
import com.example.cargotracker.quotation.interfaces.api.BookingNotificationRequest;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.CommandId;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

/**
 * 本予約の確定の入力ポート（US-04 AC1〜AC5。Bolt 23 レビュー L-1・L-3、Bolt 24・35）。見積りの公開 API と追跡番号の発行を
 * 差し替えて、受入テストで通らない分岐（見つからない・置換済み・貨物の要約が空・権限の先行・判定の順序・同時の確定の負け）を確かめる。
 */
class BookingCommandServiceTest {

    private final List<BusinessOperationEntry> operations = new ArrayList<>();

    private static final Instant NOW = Instant.parse("2026-10-08T09:00:00.123456Z");
    private static final CompanyId A_COMPANY = new CompanyId(UUID.randomUUID());

    private final InMemoryBookingRepository repository = new InMemoryBookingRepository();
    private final InMemoryBookingSagaRepository sagaRepository = new InMemoryBookingSagaRepository();
    private final AtomicInteger issued = new AtomicInteger();
    private final RecordingBookableQuotationQuery quotationQuery =
            new RecordingBookableQuotationQuery(request -> this.quotation);
    private final List<Object> published = new ArrayList<>();
    private final List<BookingNotificationRequest> notified = new ArrayList<>();
    private BookingNotificationReceipt receipt = new BookingNotificationReceipt.Booked();
    private BookableQuotationResult quotation = bookable(BookingFixture.terms().cargoSummary());
    private final Logger logger = (Logger) LoggerFactory.getLogger(BookingCommandService.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    private final BookingCommandService service = serviceWith(repository);

    @BeforeEach
    void captureLogs() {
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void releaseLogs() {
        logger.detachAppender(logs);
    }

    private BookingCommandService serviceWith(InMemoryBookingRepository bookingRepository) {
        return new BookingCommandService(
                bookingRepository,
                sagaRepository,
                () -> {
                    issued.incrementAndGet();
                    return BookingFixture.TRACKING_NUMBER;
                },
                new QuotationBookability(quotationQuery),
                new QuotationBookingNotifications(request -> {
                    notified.add(request);
                    return receipt;
                }),
                published::add,
                Clock.fixed(NOW, ZoneOffset.UTC),
                operations::add);
    }

    @Test
    void 確定すると照会と同じcommit時刻で予約と予約サガを保存しDE07を発行する() {
        BookingConfirmationOutcome outcome = service.confirm(command(Role.SALES, true));

        assertThat(outcome).isEqualTo(new BookingConfirmationOutcome.Confirmed(BookingFixture.TRACKING_NUMBER));
        assertThat(quotationQuery.all())
                .as("業務番号と見積り番号で、commit 時刻を渡して照会する（ADR-016、D-4）")
                .containsExactly(new BookableQuotationRequest(
                        "TR-2026-0001", 1, new UtcInstant(NOW), actor(BookingFixture.SALES, Role.SALES)));
        Booking booking = repository.findAll().getFirst();
        assertThat(booking.currentVersion().committedAt()).isEqualTo(new UtcInstant(NOW));
        assertThat(sagaRepository.findByBookingId(booking.id()).orElseThrow().status())
                .isEqualTo(BookingSagaStatus.IN_PROGRESS);
        assertThat(published).singleElement().isInstanceOf(BookingConfirmed.class);
    }

    @Test
    void 確定と同じ処理で見積りに予約確定済みを知らせる_Bolt62() {
        service.confirm(command(Role.SALES, true));

        Booking booking = repository.findAll().getFirst();
        BookingTerms terms = BookingFixture.terms();
        assertThat(notified)
                .containsExactly(new BookingNotificationRequest(
                        terms.transportRequestId(),
                        terms.transportRequestVersionNo(),
                        terms.quotationId(),
                        booking.id().value()));
    }

    @Test
    void 見積りが予約確定済みを受け付けなければ確定を失敗させDE07を発行しない_Bolt62() {
        receipt = new BookingNotificationReceipt.NotBooked(BookingNotificationReceipt.NotBooked.NOT_READY_TO_BOOK);

        var salesCommand = command(Role.SALES, true);

        assertThatThrownBy(() -> service.confirm(salesCommand))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("NOT_READY_TO_BOOK");

        assertThat(published).isEmpty();
    }

    @Test
    void 見積りの照会で確定できないときは知らせない_Bolt62() {
        quotation = new BookableQuotationResult.NotBookable(BookableQuotationResult.NotBookable.VOIDED);

        assertThat(service.confirm(command(Role.SALES, true)))
                .isEqualTo(new BookingConfirmationOutcome.QuotationUnavailable(QuotationUnavailability.VOIDED));
        assertThat(notified).isEmpty();
    }

    @Test
    void 見つからない見積りと置換済みの見積りは理由で返し追跡番号を発行しない() {
        quotation = new BookableQuotationResult.NotBookable(BookableQuotationResult.NotBookable.QUOTATION_NOT_FOUND);
        assertThat(service.confirm(command(Role.SALES, true)))
                .isEqualTo(new BookingConfirmationOutcome.QuotationUnavailable(QuotationUnavailability.NOT_FOUND));

        quotation = new BookableQuotationResult.NotBookable(BookableQuotationResult.NotBookable.REPLACED);
        assertThat(service.confirm(command(Role.SALES, true)))
                .isEqualTo(new BookingConfirmationOutcome.QuotationUnavailable(QuotationUnavailability.REPLACED));

        assertThat(issued).hasValue(0);
        assertThat(repository.findAll()).isEmpty();
        assertThat(published).isEmpty();
    }

    @Test
    void 見積りの公開APIが担当範囲の外と返せば範囲の外を返し追跡番号を発行しない() {
        // 行 3（V3）。controller の先の確かめの後に担当企業が変わったときの守り
        quotation = new BookableQuotationResult.OutOfScope("TR-2026-0001", 1);

        assertThat(service.confirm(command(Role.SALES, true)))
                .isEqualTo(new BookingConfirmationOutcome.OutOfScope("TR-2026-0001", 1));
        assertThat(issued).hasValue(0);
        assertThat(repository.findAll()).isEmpty();
        assertThat(published).isEmpty();
    }

    @Test
    void 貨物の要約が空なら必須の貨物情報を不足条件で返し追跡番号を発行しない() {
        quotation = bookable(" ");

        assertThat(service.confirm(command(Role.SALES, true)))
                .isEqualTo(new BookingConfirmationOutcome.MissingConditions(List.of(BookingCondition.REQUIRED_CARGO)));
        assertThat(issued).hasValue(0);
        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void 貨物の要約が空で営業担当者の確認もなければ2つの不足条件をまとめて返し追跡番号を発行しない() {
        // 1 回の送信でまとめて示す（US-04 AC3。Bolt 35）
        quotation = bookable(" ");

        assertThat(service.confirm(command(Role.SALES, false)))
                .isEqualTo(new BookingConfirmationOutcome.MissingConditions(
                        List.of(BookingCondition.REQUIRED_CARGO, BookingCondition.STAFF_CONFIRMATION)));
        assertThat(issued).hasValue(0);
        assertThat(repository.findAll()).isEmpty();
    }

    @ParameterizedTest(name = "{0} は特殊貨物の拒否")
    @ValueSource(strings = {"DANGEROUS", "REEFER", "OTHER_SPECIAL"})
    void 特殊貨物を含む見積りは特殊貨物の拒否を返し追跡番号を発行しない(String cargoCategory) {
        quotation = bookable(cargoCategory, BookingFixture.terms().cargoSummary());

        assertThat(service.confirm(command(Role.SALES, true))).isEqualTo(new BookingConfirmationOutcome.SpecialCargo());
        assertThat(issued).hasValue(0);
        assertThat(repository.findAll()).isEmpty();
        assertThat(published).isEmpty();
    }

    @Test
    void 特殊貨物は確定条件の不足より先に判定する() {
        // 直せない拒否を先に示す（直せる不足を直しても確定できないため。B-INV-04、Bolt 35）
        quotation = bookable("REEFER", " ");

        assertThat(service.confirm(command(Role.SALES, false)))
                .isEqualTo(new BookingConfirmationOutcome.SpecialCargo());
        assertThat(issued).hasValue(0);
    }

    @Test
    void 営業担当者でなければ見積りを照会せずに拒否する() {
        quotation = new BookableQuotationResult.NotBookable(BookableQuotationResult.NotBookable.EXPIRED);

        assertThat(service.confirm(command(Role.SHIPPER, false))).isEqualTo(new BookingConfirmationOutcome.Forbidden());
        assertThat(quotationQuery.all()).isEmpty();
        assertThat(issued).hasValue(0);
    }

    @Test
    void 同じコマンドIDの再送は見積りを照会せず追跡番号を発行せず最初の追跡番号を返す() {
        CommandId commandId = CommandId.random();
        service.confirm(command(commandId, BookingFixture.SALES, Role.SALES, true));
        quotation = new BookableQuotationResult.NotBookable(BookableQuotationResult.NotBookable.EXPIRED);

        assertThat(service.confirm(command(commandId, BookingFixture.SALES, Role.SALES, true)))
                .as("確定の後に見積りが失効しても、再送には最初の結果を返す（H1）")
                .isEqualTo(new BookingConfirmationOutcome.Confirmed(BookingFixture.TRACKING_NUMBER));
        assertThat(quotationQuery.all()).hasSize(1);
        assertThat(issued).hasValue(1);
        assertThat(repository.findAll()).hasSize(1);
        assertThat(published).hasSize(1);
    }

    @Test
    void 同じコマンドIDで内容が違えば衝突として拒否し警告のログを残す() {
        CommandId commandId = CommandId.random();
        service.confirm(command(commandId, BookingFixture.SALES, Role.SALES, true));

        assertThat(service.confirm(command(commandId, UUID.randomUUID(), Role.SALES, true)))
                .isEqualTo(new BookingConfirmationOutcome.CommandConflict());
        assertThat(quotationQuery.all()).hasSize(1);
        assertThat(repository.findAll()).hasSize(1);
        assertThat(logs.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage())
                    .contains(commandId.value().toString())
                    .contains("TR-2026-0001")
                    .contains("見積 1");
        });
    }

    @Test
    void 同じ見積りの予約があれば見積りを照会せず追跡番号を発行せず既存の追跡番号を返す() {
        service.confirm(command(CommandId.random(), BookingFixture.SALES, Role.SALES, true));
        quotation = new BookableQuotationResult.NotBookable(BookableQuotationResult.NotBookable.EXPIRED);

        assertThat(service.confirm(command(CommandId.random(), UUID.randomUUID(), Role.SALES, true)))
                .as("確定の後に見積りが失効しても、同じ見積りの予約があれば既存の追跡番号を返す（H1）")
                .isEqualTo(new BookingConfirmationOutcome.AlreadyBooked(BookingFixture.TRACKING_NUMBER));
        assertThat(quotationQuery.all()).hasSize(1);
        assertThat(issued).hasValue(1);
        assertThat(repository.findAll()).hasSize(1);
    }

    @Test
    void 拒否した要求は処理済みコマンドに記録せず同じコマンドIDで直して送り直せる() {
        CommandId commandId = CommandId.random();
        assertThat(service.confirm(command(commandId, BookingFixture.SALES, Role.SALES, false)))
                .isInstanceOf(BookingConfirmationOutcome.MissingConditions.class);

        assertThat(service.confirm(command(commandId, BookingFixture.SALES, Role.SALES, true)))
                .isEqualTo(new BookingConfirmationOutcome.Confirmed(BookingFixture.TRACKING_NUMBER));
        assertThat(repository.findProcessedCommand(commandId)).isPresent();
    }

    @Test
    void 確定すると処理済みコマンドを予約と一緒に記録する() {
        CommandId commandId = CommandId.random();
        service.confirm(command(commandId, BookingFixture.SALES, Role.SALES, true));

        assertThat(repository.findProcessedCommand(commandId)).hasValueSatisfying(processed -> {
            assertThat(processed.trackingNumber()).isEqualTo(BookingFixture.TRACKING_NUMBER);
            assertThat(processed.bookingId())
                    .isEqualTo(repository.findAll().getFirst().id());
            assertThat(processed.processedAt()).isEqualTo(new UtcInstant(NOW));
            assertThat(processed.sameContentAs(ProcessedCommand.confirmBookingPayloadHash(
                            "TR-2026-0001", 1, new UserId(BookingFixture.SALES))))
                    .isTrue();
        });
    }

    @Test
    void 同時の確定で同じ見積りの一意制約に負けたら読み直して既存の追跡番号を返す() {
        TrackingNumber winner = new TrackingNumber("CTWNNERABCDEFG");
        InMemoryBookingRepository racing = new InMemoryBookingRepository() {
            private boolean firstLookup = true;

            @Override
            public synchronized Optional<TrackingNumber> findTrackingNumber(
                    String transportRequestNumber, int quotationNo) {
                // 1 回目の照会の後に、別の確定が先に保存した状態を作る
                if (firstLookup) {
                    firstLookup = false;
                    return Optional.empty();
                }
                return Optional.of(winner);
            }

            @Override
            public synchronized void save(Booking booking, UUID operator, ProcessedCommand processedCommand) {
                throw new DuplicateBookingException("同じ見積りの予約がすでにある", null);
            }
        };

        assertThat(serviceWith(racing).confirm(command(CommandId.random(), BookingFixture.SALES, Role.SALES, true)))
                .isEqualTo(new BookingConfirmationOutcome.AlreadyBooked(winner));
        assertThat(published).isEmpty();
    }

    @Test
    void 同時の確定で同じコマンドIDの確定に負けたら読み直して最初の追跡番号を返す() {
        CommandId commandId = CommandId.random();
        TrackingNumber winner = new TrackingNumber("CTWNNERABCDEFG");
        InMemoryBookingRepository racing = new InMemoryBookingRepository() {
            private boolean firstLookup = true;

            @Override
            public synchronized Optional<ProcessedCommand> findProcessedCommand(CommandId id) {
                // 1 回目の照会の後に、同じコマンド ID の確定が先に保存した状態を作る
                if (firstLookup) {
                    firstLookup = false;
                    return Optional.empty();
                }
                return Optional.of(ProcessedCommand.confirmBooking(
                        id,
                        "TR-2026-0001",
                        1,
                        new UserId(BookingFixture.SALES),
                        new BookingId(UUID.randomUUID()),
                        winner,
                        new UtcInstant(NOW)));
            }

            @Override
            public synchronized void save(Booking booking, UUID operator, ProcessedCommand processedCommand) {
                throw new DuplicateBookingException("同じ見積りの予約がすでにある", null);
            }
        };

        assertThat(serviceWith(racing).confirm(command(commandId, BookingFixture.SALES, Role.SALES, true)))
                .isEqualTo(new BookingConfirmationOutcome.Confirmed(winner));
        assertThat(published).isEmpty();
    }

    @Test
    void 一意制約に負けたのに読み直しで何も見つからなければ技術の失敗にする() {
        InMemoryBookingRepository broken = new InMemoryBookingRepository() {
            @Override
            public synchronized void save(Booking booking, UUID operator, ProcessedCommand processedCommand) {
                throw new DuplicateBookingException("同じ見積りの予約がすでにある", null);
            }
        };

        BookingCommandService brokenService = serviceWith(broken);
        ConfirmBookingCommand command = command(CommandId.random(), BookingFixture.SALES, Role.SALES, true);
        assertThatThrownBy(() -> brokenService.confirm(command))
                .isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(DuplicateBookingException.class);
    }

    @Test
    void 本予約の確定は見積りの行を押さえる確定用の照会を使う() {
        // Bolt 37e2（ADR-016 :55）。今の照会はロックしないので、確定では使わない
        service.confirm(command(Role.SALES, true));

        assertThat(quotationQuery.confirmations()).hasSize(1);
        assertThat(quotationQuery.finds()).isEmpty();
    }

    @Test
    void 同時の確定に負けて読み直したことを情報のログに残す() {
        TrackingNumber winner = new TrackingNumber("CTWNNERABCDEFG");
        InMemoryBookingRepository racing = new InMemoryBookingRepository() {
            private boolean firstLookup = true;

            @Override
            public synchronized Optional<TrackingNumber> findTrackingNumber(
                    String transportRequestNumber, int quotationNo) {
                if (firstLookup) {
                    firstLookup = false;
                    return Optional.empty();
                }
                return Optional.of(winner);
            }

            @Override
            public synchronized void save(Booking booking, UUID operator, ProcessedCommand processedCommand) {
                throw new DuplicateBookingException("同じ見積りの予約がすでにある", null);
            }
        };

        serviceWith(racing).confirm(command(CommandId.random(), BookingFixture.SALES, Role.SALES, true));

        assertThat(logs.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.INFO);
            assertThat(event.getFormattedMessage()).contains("TR-2026-0001").contains("見積 1");
        });
    }

    private static ConfirmBookingCommand command(Role role, boolean staffConfirmed) {
        return command(CommandId.random(), BookingFixture.SALES, role, staffConfirmed);
    }

    private static ConfirmBookingCommand command(
            CommandId commandId, UUID operator, Role role, boolean staffConfirmed) {
        return new ConfirmBookingCommand(commandId, "TR-2026-0001", 1, actor(operator, role), staffConfirmed);
    }

    private static AuthenticatedActor actor(UUID operator, Role role) {
        return new AuthenticatedActor(new UserId(operator), A_COMPANY, Set.of(role), "担当", "A 社");
    }

    private static BookableQuotationResult bookable(String cargoSummary) {
        return bookable(BookingFixture.terms().cargoCategory(), cargoSummary);
    }

    private static BookableQuotationResult bookable(String cargoCategory, String cargoSummary) {
        var terms = BookingFixture.terms();
        return new BookableQuotationResult.Bookable(
                terms.transportRequestId(),
                terms.transportRequestVersionNo(),
                terms.transportRequestNumber(),
                terms.quotationId(),
                1,
                terms.shipperCompanyId(),
                terms.consigneeCompanyId(),
                terms.routingCaseNumber(),
                terms.routeVersionNo(),
                cargoCategory,
                cargoSummary,
                terms.shipperApproverId(),
                new UtcInstant(NOW.minusSeconds(3600)),
                new UtcInstant(NOW.plusSeconds(3600)));
    }

    @Test
    void 確定したら追跡番号と見積り番号で1件残す_US17() {
        var salesCommand = command(Role.SALES, true);

        service.confirm(salesCommand);

        assertThat(operations)
                .containsExactly(new BusinessOperationEntry(
                        BusinessOperation.BOOKING_CONFIRMED,
                        salesCommand.operator(),
                        BookingFixture.TRACKING_NUMBER.value(),
                        1,
                        null,
                        "CONFIRMED",
                        new UtcInstant(NOW)));
    }

    @Test
    void 再送と別の確定には記録を足さない_US17() {
        CommandId commandId = CommandId.random();
        service.confirm(command(commandId, BookingFixture.SALES, Role.SALES, true));

        service.confirm(command(commandId, BookingFixture.SALES, Role.SALES, true));
        service.confirm(command(commandId, UUID.randomUUID(), Role.SALES, true));
        service.confirm(command(CommandId.random(), BookingFixture.SALES, Role.SALES, true));

        assertThat(operations).hasSize(1);
    }

    @Test
    void 拒否した確定と戻る確定は残さない_US17() {
        service.confirm(command(Role.SHIPPER, true));
        service.confirm(command(Role.SALES, false));
        quotation = new BookableQuotationResult.NotBookable(BookableQuotationResult.NotBookable.VOIDED);
        service.confirm(command(Role.SALES, true));
        quotation = bookable(BookingFixture.terms().cargoSummary());
        receipt = new BookingNotificationReceipt.NotBooked(BookingNotificationReceipt.NotBooked.NOT_READY_TO_BOOK);
        var salesCommand = command(Role.SALES, true);

        assertThatThrownBy(() -> service.confirm(salesCommand)).isInstanceOf(IllegalStateException.class);
        assertThat(operations).isEmpty();
    }
}
