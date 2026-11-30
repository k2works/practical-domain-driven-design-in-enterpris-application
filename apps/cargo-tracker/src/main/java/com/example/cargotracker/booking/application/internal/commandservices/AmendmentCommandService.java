package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingAmendmentEscalations;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingCargoMovements;
import com.example.cargotracker.booking.application.sagas.BookingSaga;
import com.example.cargotracker.booking.application.sagas.BookingSagaRepository;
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
    private final TrackingAmendmentEscalations escalations;
    private final Clock clock;

    public AmendmentCommandService(
            BookingRepository repository,
            BookingSagaRepository sagaRepository,
            TrackingCargoMovements cargoMovements,
            TrackingAmendmentEscalations escalations,
            Clock clock) {
        this.repository = repository;
        this.sagaRepository = sagaRepository;
        this.cargoMovements = cargoMovements;
        this.escalations = escalations;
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
        // ほかの操作で更新された予約への古い画面からの申請は、いまの状態が許しても受け付けない（US-05 AC7）
        if (locked.differsFrom(command.expectedVersion())) {
            return new AmendmentRequestOutcome.Rejected(AmendmentRejection.STALE_VERSION);
        }
        return switch (locked.requestAmendment(
                command.kind(),
                command.detail(),
                command.operator().userId().value(),
                new UtcInstant(clock.instant()))) {
            case AmendmentRequestResult.Accepted accepted ->
                record(accepted, command.operator().userId().value());
            case AmendmentRequestResult.Refused(var rejection) -> new AmendmentRequestOutcome.Rejected(rejection);
        };
    }

    /** 受け付けた申請を保存する。集荷の実績があれば、承認を待たせず有人対応へ引き継いで保存する（US-05 AC6。B-INV-07）。 */
    private AmendmentRequestOutcome record(AmendmentRequestResult.Accepted accepted, UUID operator) {
        int requestNo = accepted.request().requestNo();
        if (!cargoMoved(accepted.booking())) {
            repository.saveAmendmentRequest(accepted.booking(), accepted.request(), operator);
            return new AmendmentRequestOutcome.Requested(requestNo);
        }
        AmendmentHandoverResult handedOver = AmendmentHandovers.handOver(
                escalations, accepted.booking(), accepted.request(), new UtcInstant(clock.instant()));
        repository.saveAmendmentRequest(handedOver.booking(), handedOver.request(), operator);
        return new AmendmentRequestOutcome.HandedOver(
                requestNo, handedOver.request().handover().orElseThrow().caseNumber());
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
        return new AmendmentDecisionOutcome.Decided(decided.booking().status());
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
