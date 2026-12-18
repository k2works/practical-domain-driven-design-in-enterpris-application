package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.application.internal.commands.ConfirmAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingAmendmentEscalations;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingCargoMovements;
import com.example.cargotracker.booking.application.sagas.BookingSaga;
import com.example.cargotracker.booking.application.sagas.BookingSagaRepository;
import com.example.cargotracker.booking.domain.events.AmendmentRouteRedesignRequested;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentConfirmationResult;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentHandoverResult;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.BusinessOperationRecorder;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 本予約の後の変更・取消しの申請の入力ポート（US-05 AC3。Bolt 64）。荷主担当者が自社の予約にだけ申請できる（BR-07）。予約の行を押さえてから
 * 判定するので、同時の申請と集荷の通知は直列になる。
 */
@Service
public class AmendmentCommandService {

    private final BookingRepository repository;
    private final AmendmentBookingLock lock;
    private final BookingSagaRepository sagaRepository;
    private final TrackingCargoMovements cargoMovements;
    private final TrackingAmendmentEscalations escalations;
    private final Clock clock;
    private final BusinessOperationRecorder recorder;
    private final ApplicationEventPublisher eventPublisher;

    public AmendmentCommandService(
            BookingRepository repository,
            BookingSagaRepository sagaRepository,
            TrackingCargoMovements cargoMovements,
            TrackingAmendmentEscalations escalations,
            Clock clock,
            BusinessOperationRecorder recorder,
            ApplicationEventPublisher eventPublisher) {
        this.repository = repository;
        this.lock = new AmendmentBookingLock(repository);
        this.sagaRepository = sagaRepository;
        this.cargoMovements = cargoMovements;
        this.escalations = escalations;
        this.clock = clock;
        this.recorder = recorder;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public AmendmentRequestOutcome request(RequestAmendmentCommand command) {
        return switch (lock.forShipper(command.operator(), command.trackingNumber())) {
            case AmendmentBookingLock.Result.Forbidden _ -> new AmendmentRequestOutcome.Forbidden();
            case AmendmentBookingLock.Result.NotFound _ -> new AmendmentRequestOutcome.NotFound();
            case AmendmentBookingLock.Result.OutOfScope _ -> new AmendmentRequestOutcome.OutOfScope();
            case AmendmentBookingLock.Result.Locked(var locked) -> request(locked, command);
        };
    }

    /** 押さえた予約への申請を受け付ける。 */
    private AmendmentRequestOutcome request(Booking locked, RequestAmendmentCommand command) {
        // ほかの操作で更新された予約への古い画面からの申請は、いまの状態が許しても受け付けない（US-05 AC7）
        if (locked.differsFrom(command.expectedVersion())) {
            return new AmendmentRequestOutcome.Rejected(AmendmentRejection.STALE_VERSION);
        }
        return switch (locked.requestAmendment(
                command.kind(),
                command.detail(),
                command.operator().userId().value(),
                new UtcInstant(clock.instant()))) {
            case AmendmentRequestResult.Accepted accepted -> save(accepted, command.operator());
            case AmendmentRequestResult.Refused(var rejection) -> new AmendmentRequestOutcome.Rejected(rejection);
        };
    }

    /** 受け付けた申請を保存する。集荷の実績があれば、承認を待たせず有人対応へ引き継いで保存する（US-05 AC6。B-INV-07）。 */
    private AmendmentRequestOutcome save(AmendmentRequestResult.Accepted accepted, AuthenticatedActor actor) {
        UUID operator = actor.userId().value();
        int requestNo = accepted.request().requestNo();
        if (!cargoMoved(accepted.booking())) {
            repository.saveAmendmentRequest(accepted.booking(), accepted.request(), operator);
            recordRequest(accepted.booking(), accepted.request(), actor);
            return new AmendmentRequestOutcome.Requested(requestNo);
        }
        AmendmentHandoverResult handedOver = AmendmentHandovers.handOver(
                escalations, accepted.booking(), accepted.request(), new UtcInstant(clock.instant()));
        repository.saveAmendmentRequest(handedOver.booking(), handedOver.request(), operator);
        recordRequest(handedOver.booking(), handedOver.request(), actor);
        return new AmendmentRequestOutcome.HandedOver(
                requestNo, handedOver.request().handover().orElseThrow().caseNumber());
    }

    /** 受け付けた申請を残す。申請の内容は写さない（ADR-028）。 */
    private void recordRequest(Booking booking, AmendmentRequest request, AuthenticatedActor operator) {
        BusinessOperation operation =
                switch (request.kind()) {
                    case CHANGE -> BusinessOperation.BOOKING_CHANGE_REQUESTED;
                    case CANCELLATION -> BusinessOperation.BOOKING_CANCELLATION_REQUESTED;
                };
        record(operation, operator, booking, request, null);
    }

    /** 成立した承認と却下を残す。有人対応に引き継いだだけの判断は残さない（CP-68-1-3-2）。 */
    private void recordDecision(Booking booking, AmendmentRequest request, DecideAmendmentCommand command) {
        BusinessOperation operation =
                switch (request.kind()) {
                    case CHANGE ->
                        command.approve()
                                ? BusinessOperation.BOOKING_CHANGE_APPROVED
                                : BusinessOperation.BOOKING_CHANGE_REJECTED;
                    case CANCELLATION ->
                        command.approve()
                                ? BusinessOperation.BOOKING_CANCELLATION_APPROVED
                                : BusinessOperation.BOOKING_CANCELLATION_REJECTED;
                };
        record(operation, command.operator(), booking, request, AmendmentStatus.PENDING.name());
    }

    private void record(
            BusinessOperation operation,
            AuthenticatedActor operator,
            Booking booking,
            AmendmentRequest request,
            String before) {
        recorder.record(new BusinessOperationEntry(
                operation,
                operator,
                booking.trackingNumber().value(),
                request.requestNo(),
                before,
                request.status().name(),
                new UtcInstant(clock.instant())));
    }

    /** 予約が集荷の後か、予約への通知が届く前でも追跡に実績があるか。追跡の開始の前の予約は、追跡に確かめない。 */
    private boolean cargoMoved(Booking booking) {
        return booking.afterPickup()
                || (trackingStarted(booking)
                        && cargoMovements
                                .checkBeforePickup(booking.id(), booking.trackingNumber())
                                .filter(AmendmentDecisionRejection.CARGO_MOVED::equals)
                                .isPresent());
    }

    private boolean trackingStarted(Booking booking) {
        return sagaRepository
                .findByBookingId(booking.id())
                .map(BookingSaga::isCompleted)
                .orElse(false);
    }

    /**
     * 申請を承認または却下する（US-05 AC5。Bolt 65）。営業担当者が担当企業の予約だけを判断する（B-INV-10）。取消しの承認は、予約の行を
     * 押さえた後、同じトランザクションで追跡に実績を確かめて追跡の予約状態を取消済みにする（B-INV-06。ADR-024）。行を押さえる順は、
     * 予約、追跡の記録。
     */
    @Transactional
    public AmendmentDecisionOutcome decide(DecideAmendmentCommand command) {
        return switch (lock.forSales(command.operator(), command.trackingNumber())) {
            case AmendmentBookingLock.Result.Forbidden _ -> new AmendmentDecisionOutcome.Forbidden();
            case AmendmentBookingLock.Result.NotFound _ -> new AmendmentDecisionOutcome.NotFound();
            case AmendmentBookingLock.Result.OutOfScope _ -> new AmendmentDecisionOutcome.OutOfScope();
            case AmendmentBookingLock.Result.Locked(var locked) -> decideRequest(locked, command);
        };
    }

    /** 押さえた予約の、番号の申請を探して判断する。 */
    private AmendmentDecisionOutcome decideRequest(Booking locked, DecideAmendmentCommand command) {
        Optional<AmendmentRequest> target = locked.findAmendmentRequest(command.requestNo());
        if (target.isEmpty()) {
            return new AmendmentDecisionOutcome.NotFound();
        }
        return decide(locked, target.get(), command);
    }

    /** 押さえた予約の申請を判断する。 */
    private AmendmentDecisionOutcome decide(Booking locked, AmendmentRequest target, DecideAmendmentCommand command) {
        // 判断の済んだ申請は、そのことを先に示す（集約が断る）。承認待ちなら、古い画面からの判断を受け付けない（US-05 AC7）
        if (target.status() == AmendmentStatus.PENDING && locked.differsFrom(command.expectedVersion())) {
            return new AmendmentDecisionOutcome.Rejected(AmendmentDecisionRejection.STALE_VERSION);
        }
        UUID operator = command.operator().userId().value();
        AmendmentKind kind = target.kind();
        return switch (judge(locked, kind, command, operator)) {
            // 集荷の後に残った承認待ちの申請は、承認できないので引き継ぐ（US-05 AC6）
            case AmendmentDecisionResult.Refused(var rejection)
            when rejection == AmendmentDecisionRejection.NOT_BEFORE_PICKUP && locked.afterPickup() ->
                handOver(locked, command.requestNo(), operator);
            case AmendmentDecisionResult.Refused(var rejection) -> new AmendmentDecisionOutcome.Rejected(rejection);
            case AmendmentDecisionResult.Decided decided -> confirm(locked, decided, kind, command, operator);
        };
    }

    private AmendmentDecisionOutcome confirm(
            Booking locked,
            AmendmentDecisionResult.Decided decided,
            AmendmentKind kind,
            DecideAmendmentCommand command,
            UUID operator) {
        Optional<AmendmentDecisionRejection> refused =
                command.approve() ? confirmWithTracking(decided.booking(), kind) : Optional.empty();
        if (refused.filter(AmendmentDecisionRejection.CARGO_MOVED::equals).isPresent()) {
            return handOver(locked, command.requestNo(), operator);
        }
        if (refused.isPresent()) {
            return new AmendmentDecisionOutcome.Rejected(refused.get());
        }
        repository.saveAmendmentDecision(decided.booking(), decided.request(), operator);
        recordDecision(decided.booking(), decided.request(), command);
        requestRouteRedesign(decided.booking(), kind, command);
        return new AmendmentDecisionOutcome.Decided(decided.booking().status());
    }

    /**
     * 経路に影響する変更を承認したとき、予約が合意している経路版の再設計を経路設計に依頼する（DE-37。US-05 AC4。Bolt 99-2）。同じトランザクションで
     * 発行し、保存が戻れば出さない。
     */
    private void requestRouteRedesign(Booking booking, AmendmentKind kind, DecideAmendmentCommand command) {
        if (!command.approve() || kind != AmendmentKind.CHANGE || !command.routeAffected()) {
            return;
        }
        var terms = booking.agreedVersion().terms();
        eventPublisher.publishEvent(new AmendmentRouteRedesignRequested(
                booking.id().value(),
                booking.trackingNumber().value(),
                command.requestNo(),
                terms.routingCaseNumber(),
                terms.routeVersionNo(),
                new UtcInstant(clock.instant())));
    }

    /**
     * 変更中の予約を確定済みに戻す（US-05 AC4、B-INV-01・08。Bolt 99-1）。営業担当者が担当企業の予約だけを確定できる（B-INV-10）。
     * 予約の行を押さえてから判定し、古い画面からの確定は受け付けない（B-INV-09）。確定した版を足して保存し、同じトランザクションで監査に残す。
     */
    @Transactional
    public AmendmentConfirmationOutcome confirmAmendment(ConfirmAmendmentCommand command) {
        return switch (lock.forSales(command.operator(), command.trackingNumber())) {
            case AmendmentBookingLock.Result.Forbidden _ -> new AmendmentConfirmationOutcome.Forbidden();
            case AmendmentBookingLock.Result.NotFound _ -> new AmendmentConfirmationOutcome.NotFound();
            case AmendmentBookingLock.Result.OutOfScope _ -> new AmendmentConfirmationOutcome.OutOfScope();
            case AmendmentBookingLock.Result.Locked(var locked) -> confirmAmendment(locked, command);
        };
    }

    /** 押さえた変更中の予約を確定する。 */
    private AmendmentConfirmationOutcome confirmAmendment(Booking locked, ConfirmAmendmentCommand command) {
        if (locked.differsFrom(command.expectedVersion())) {
            return new AmendmentConfirmationOutcome.Stale();
        }
        UUID operator = command.operator().userId().value();
        UtcInstant at = new UtcInstant(clock.instant());
        return switch (locked.confirmAmendment(operator, at)) {
            case AmendmentConfirmationResult.Refused(var refusal) -> new AmendmentConfirmationOutcome.Rejected(refusal);
            case AmendmentConfirmationResult.Confirmed(var confirmed) -> {
                repository.saveAmendmentConfirmation(confirmed, operator);
                recorder.record(new BusinessOperationEntry(
                        BusinessOperation.BOOKING_AMENDMENT_CONFIRMED,
                        command.operator(),
                        confirmed.trackingNumber().value(),
                        confirmed.agreedVersion().versionNo(),
                        BookingStatus.AMENDING.name(),
                        confirmed.status().name(),
                        at));
                yield new AmendmentConfirmationOutcome.Confirmed();
            }
        };
    }

    private AmendmentDecisionOutcome handOver(Booking booking, int requestNo, UUID operator) {
        AmendmentRequest pending = booking.findAmendmentRequest(requestNo).orElseThrow();
        if (pending.status() != AmendmentStatus.PENDING) {
            return new AmendmentDecisionOutcome.Rejected(AmendmentDecisionRejection.ALREADY_DECIDED);
        }
        AmendmentHandoverResult handedOver =
                AmendmentHandovers.handOver(escalations, booking, pending, new UtcInstant(clock.instant()));
        repository.saveAmendmentHandover(handedOver.booking(), handedOver.request(), operator);
        return new AmendmentDecisionOutcome.HandedOver(
                handedOver.request().handover().orElseThrow().caseNumber());
    }

    private AmendmentDecisionResult judge(
            Booking booking, AmendmentKind kind, DecideAmendmentCommand command, UUID operator) {
        UtcInstant decidedAt = new UtcInstant(clock.instant());
        if (!command.approve()) {
            return booking.rejectAmendment(command.requestNo(), operator, decidedAt, command.note());
        }
        return switch (kind) {
            case CANCELLATION -> booking.approveCancellation(command.requestNo(), operator, decidedAt, command.note());
            case CHANGE ->
                booking.approveChange(
                        command.requestNo(),
                        operator,
                        decidedAt,
                        command.note(),
                        new AmendmentImpact(command.priceAffected(), command.routeAffected()));
        };
    }

    /**
     * 承認の時点の確かめ（B-INV-06。ADR-024）。追跡の開始が終わっていて、追跡に貨物が動いた実績がなければ空を返す。取消しは、同じ呼び出しで
     * 追跡を取消済みにする。
     */
    private Optional<AmendmentDecisionRejection> confirmWithTracking(Booking booking, AmendmentKind kind) {
        if (!trackingStarted(booking)) {
            return Optional.of(AmendmentDecisionRejection.TRACKING_NOT_STARTED);
        }
        return switch (kind) {
            case CANCELLATION -> cargoMovements.cancelBeforePickup(booking.id(), booking.trackingNumber());
            case CHANGE -> cargoMovements.checkBeforePickup(booking.id(), booking.trackingNumber());
        };
    }
}
