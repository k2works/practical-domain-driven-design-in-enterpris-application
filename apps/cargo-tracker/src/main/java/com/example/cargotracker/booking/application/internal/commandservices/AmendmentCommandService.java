package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingCargoMovements;
import com.example.cargotracker.booking.application.sagas.BookingSaga;
import com.example.cargotracker.booking.application.sagas.BookingSagaRepository;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 本予約の後の変更・取消しの申請の入力ポート（US-05 AC3。Bolt 64）。荷主担当者が自社の予約にだけ申請できる（BR-07）。予約の行を押さえてから
 * 判定するので、同時の申請と集荷の通知は直列になる。
 */
@Service
public class AmendmentCommandService {

    private final BookingRepository repository;
    private final BookingSagaRepository sagaRepository;
    private final TrackingCargoMovements cargoMovements;
    private final Clock clock;

    public AmendmentCommandService(
            BookingRepository repository,
            BookingSagaRepository sagaRepository,
            TrackingCargoMovements cargoMovements,
            Clock clock) {
        this.repository = repository;
        this.sagaRepository = sagaRepository;
        this.cargoMovements = cargoMovements;
        this.clock = clock;
    }

    @Transactional
    public AmendmentRequestOutcome request(RequestAmendmentCommand command) {
        if (!command.operator().hasRole(Role.SHIPPER)) {
            return new AmendmentRequestOutcome.Forbidden();
        }
        Optional<Booking> found =
                TrackingNumber.parse(command.trackingNumber()).flatMap(repository::findByTrackingNumber);
        if (found.isEmpty()) {
            return new AmendmentRequestOutcome.NotFound();
        }
        if (!found.get().shipperCompanyId().equals(command.operator().companyId())) {
            return new AmendmentRequestOutcome.OutOfScope();
        }
        Booking locked = repository.findByIdForUpdate(found.get().id()).orElseThrow();
        return switch (locked.requestAmendment(
                command.kind(),
                command.detail(),
                command.operator().userId().value(),
                new UtcInstant(clock.instant()))) {
            case AmendmentRequestResult.Accepted accepted -> {
                repository.saveAmendmentRequest(
                        accepted.booking(),
                        accepted.request(),
                        command.operator().userId().value());
                yield new AmendmentRequestOutcome.Requested(accepted.request().requestNo());
            }
            case AmendmentRequestResult.Refused(var rejection) -> new AmendmentRequestOutcome.Rejected(rejection);
        };
    }

    /**
     * 申請を承認または却下する（US-05 AC5。Bolt 65）。営業担当者が担当企業の予約だけを判断する（B-INV-10）。取消しの承認は、予約の行を
     * 押さえた後、同じトランザクションで追跡に実績を確かめて追跡の予約状態を取消済みにする（B-INV-06。ADR-024）。行を押さえる順は、
     * 予約、追跡の記録。
     */
    @Transactional
    public AmendmentDecisionOutcome decide(DecideAmendmentCommand command) {
        if (!command.operator().hasRole(Role.SALES)) {
            return new AmendmentDecisionOutcome.Forbidden();
        }
        Optional<Booking> found =
                TrackingNumber.parse(command.trackingNumber()).flatMap(repository::findByTrackingNumber);
        if (found.isEmpty()) {
            return new AmendmentDecisionOutcome.NotFound();
        }
        if (!command.operator().handlesCompany(found.get().shipperCompanyId())) {
            return new AmendmentDecisionOutcome.OutOfScope();
        }
        Booking locked = repository.findByIdForUpdate(found.get().id()).orElseThrow();
        if (locked.findAmendmentRequest(command.requestNo()).isEmpty()) {
            return new AmendmentDecisionOutcome.NotFound();
        }
        UUID operator = command.operator().userId().value();
        UtcInstant decidedAt = new UtcInstant(clock.instant());
        AmendmentDecisionResult result = command.approve()
                ? locked.approveCancellation(command.requestNo(), operator, decidedAt, command.note())
                : locked.rejectAmendment(command.requestNo(), operator, decidedAt, command.note());
        return switch (result) {
            case AmendmentDecisionResult.Refused(var rejection) -> new AmendmentDecisionOutcome.Rejected(rejection);
            case AmendmentDecisionResult.Decided decided -> save(decided, command.approve(), operator);
        };
    }

    private AmendmentDecisionOutcome save(AmendmentDecisionResult.Decided decided, boolean approve, UUID operator) {
        Booking booking = decided.booking();
        if (approve) {
            Optional<AmendmentDecisionRejection> refused = refuseCancellation(booking);
            if (refused.isPresent()) {
                return new AmendmentDecisionOutcome.Rejected(refused.get());
            }
        }
        repository.saveAmendmentDecision(booking, decided.request(), operator);
        return new AmendmentDecisionOutcome.Decided();
    }

    /** 追跡の開始が終わっていて、追跡に貨物が動いた実績がなければ、追跡を取消済みにして空を返す。 */
    private Optional<AmendmentDecisionRejection> refuseCancellation(Booking booking) {
        boolean trackingStarted = sagaRepository
                .findByBookingId(booking.id())
                .map(BookingSaga::isCompleted)
                .orElse(false);
        if (!trackingStarted) {
            return Optional.of(AmendmentDecisionRejection.TRACKING_NOT_STARTED);
        }
        return cargoMovements.cancelBeforePickup(booking.id(), booking.trackingNumber());
    }
}
