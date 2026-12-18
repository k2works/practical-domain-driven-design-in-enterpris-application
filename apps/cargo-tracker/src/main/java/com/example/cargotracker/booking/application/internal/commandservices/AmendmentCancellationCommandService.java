package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.application.internal.commands.CancelAmendmentCommand;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationAmendmentCancellations;
import com.example.cargotracker.booking.application.internal.outboundservices.acl.TrackingScheduleRestores;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentCancellationResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.BusinessOperationRecorder;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 変更中の予約を変更前の合意のまま確定済みに戻す入力ポート（US-05 AC4 の取りやめ。Bolt 101-1、D-195）。営業担当者が担当企業の予約だけを
 * 取りやめられる（B-INV-10）。予約の行を押さえてから判定し、古い画面からの取りやめは受け付けない（B-INV-09）。取りやめた版を足して保存し、
 * 同じトランザクションで、再見積りで作った新しい見積りを無効にして監査に残す。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code BookingConfiguration} が担う。
 */
@Service
public class AmendmentCancellationCommandService {

    private final BookingRepository repository;
    private final QuotationAmendmentCancellations quotations;
    private final TrackingScheduleRestores trackingSchedules;
    private final Clock clock;
    private final BusinessOperationRecorder recorder;
    private final AmendmentBookingLock lock;

    public AmendmentCancellationCommandService(
            BookingRepository repository,
            QuotationAmendmentCancellations quotations,
            TrackingScheduleRestores trackingSchedules,
            Clock clock,
            BusinessOperationRecorder recorder) {
        this.repository = repository;
        this.lock = new AmendmentBookingLock(repository);
        this.quotations = quotations;
        this.trackingSchedules = trackingSchedules;
        this.clock = clock;
        this.recorder = recorder;
    }

    @Transactional
    public AmendmentCancellationOutcome cancel(CancelAmendmentCommand command) {
        return switch (lock.forSales(command.operator(), command.trackingNumber())) {
            case AmendmentBookingLock.Result.Forbidden _ -> new AmendmentCancellationOutcome.Forbidden();
            case AmendmentBookingLock.Result.NotFound _ -> new AmendmentCancellationOutcome.NotFound();
            case AmendmentBookingLock.Result.OutOfScope _ -> new AmendmentCancellationOutcome.OutOfScope();
            case AmendmentBookingLock.Result.Locked(var locked) -> cancel(locked, command);
        };
    }

    private AmendmentCancellationOutcome cancel(Booking locked, CancelAmendmentCommand command) {
        if (locked.differsFrom(command.expectedVersion())) {
            return new AmendmentCancellationOutcome.Stale();
        }
        UUID operator = command.operator().userId().value();
        UtcInstant at = new UtcInstant(clock.instant());
        return switch (locked.cancelAmendment(operator, at)) {
            case AmendmentCancellationResult.Refused(var refusal) -> new AmendmentCancellationOutcome.Rejected(refusal);
            case AmendmentCancellationResult.Cancelled(var cancelled) -> {
                quotations.voidRequoted(
                        locked.transportRequestNumber(), locked.agreedQuotationId(), command.operator());
                repository.saveAmendmentCancellation(cancelled, operator);
                restoreTrackingSchedule(locked, cancelled, operator);
                recorder.record(new BusinessOperationEntry(
                        BusinessOperation.BOOKING_AMENDMENT_CANCELLED,
                        command.operator(),
                        cancelled.trackingNumber().value(),
                        cancelled.currentVersion().versionNo(),
                        BookingStatus.AMENDING.name(),
                        cancelled.status().name(),
                        at));
                yield new AmendmentCancellationOutcome.Cancelled();
            }
        };
    }

    /**
     * 経路の再設計が確定して予約の最新の版の経路版が合意の版と違っていたときだけ、追跡の予定を予約が戻る経路版へ戻す（D-198）。追跡の予定は
     * 再設計の確定で新しい経路版に入れ替わっているため。戻せなくても取りやめは通す（追跡が有人案件にする）。
     */
    private void restoreTrackingSchedule(Booking before, Booking cancelled, UUID operator) {
        int agreedRoute = cancelled.currentVersion().terms().routeVersionNo();
        if (before.currentVersion().terms().routeVersionNo() != agreedRoute) {
            trackingSchedules.restore(cancelled.id(), cancelled.trackingNumber(), agreedRoute, operator);
        }
    }
}
