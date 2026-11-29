package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 本予約の後の変更・取消しの申請の入力ポート（US-05 AC3。Bolt 64）。荷主担当者が自社の予約にだけ申請できる（BR-07）。予約の行を押さえてから
 * 判定するので、同時の申請と集荷の通知は直列になる。
 */
@Service
public class AmendmentCommandService {

    private final BookingRepository repository;
    private final Clock clock;

    public AmendmentCommandService(BookingRepository repository, Clock clock) {
        this.repository = repository;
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
}
