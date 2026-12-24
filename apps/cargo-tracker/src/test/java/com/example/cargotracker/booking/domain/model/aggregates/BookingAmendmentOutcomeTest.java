package com.example.cargotracker.booking.domain.model.aggregates;

import static com.example.cargotracker.booking.domain.model.BookingFixture.SALES;
import static com.example.cargotracker.booking.domain.model.BookingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.booking.domain.model.BookingFixture.allConditions;
import static com.example.cargotracker.booking.domain.model.BookingFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentOutcome;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 承認した変更の結果（確定・取りやめ）を、予約版から導く（D-201。Bolt 120）。確定は、確定していない版の次の確定した版。取りやめは、直前の確定した版と
 * 見積り・経路版が同じ確定した版。監査の記録の SQL（BookingEvidenceMapper.xml）と同じ規則で、スキーマは変えない。
 */
class BookingAmendmentOutcomeTest {

    private static final BookingId ID = new BookingId(UUID.fromString("00000000-0000-0000-0000-0000000e0001"));
    private static final UUID SHIPPER_USER = UUID.fromString("00000000-0000-0000-0000-000000000301");
    private static final UUID DECIDER = UUID.fromString("00000000-0000-0000-0000-000000000201");
    private static final UUID DESIGNER = UUID.fromString("00000000-0000-0000-0000-000000000501");
    private static final UtcInstant CONFIRMED_AT = new UtcInstant(Instant.parse("2026-10-07T07:00:00Z"));
    private static final UtcInstant REQUESTED_AT = new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"));
    private static final UtcInstant DECIDED_AT = new UtcInstant(Instant.parse("2026-10-09T02:00:00Z"));
    private static final UtcInstant REASSIGNED_AT = new UtcInstant(Instant.parse("2026-10-12T00:00:00Z"));
    private static final UtcInstant COMMITTED_AT = new UtcInstant(Instant.parse("2026-10-13T00:00:00Z"));
    private static final String CASE = "RC-2026-0001";

    @Test
    void 変更中のあいだは結果がない() {
        Booking amending = amending(new AmendmentImpact(false, true));

        assertThat(amending.outcomeOf(amending.findAmendmentRequest(1).orElseThrow()))
                .isEmpty();
    }

    @Test
    void 確定した変更は確定した予約版の番号を結果にする() {
        Booking confirmed = ((AmendmentConfirmationResult.Confirmed)
                        assigned(amending(new AmendmentImpact(false, true))).confirmAmendment(DECIDER, COMMITTED_AT))
                .booking();

        assertThat(confirmed.outcomeOf(confirmed.findAmendmentRequest(1).orElseThrow()))
                .contains(new AmendmentOutcome.Confirmed(4));
    }

    @Test
    void 取りやめた変更は取りやめの時刻を結果にする() {
        Booking cancelled = ((AmendmentCancellationResult.Cancelled)
                        amending(new AmendmentImpact(true, false)).cancelAmendment(DECIDER, COMMITTED_AT))
                .booking();

        assertThat(cancelled.outcomeOf(cancelled.findAmendmentRequest(1).orElseThrow()))
                .contains(new AmendmentOutcome.Cancelled(COMMITTED_AT));
    }

    @Test
    void 経路を割り当てた後に取りやめても取りやめになる() {
        Booking cancelled = ((AmendmentCancellationResult.Cancelled)
                        assigned(amending(new AmendmentImpact(false, true))).cancelAmendment(DECIDER, COMMITTED_AT))
                .booking();

        assertThat(cancelled.outcomeOf(cancelled.findAmendmentRequest(1).orElseThrow()))
                .contains(new AmendmentOutcome.Cancelled(COMMITTED_AT));
    }

    @Test
    void 影響のない変更と変更でない申請には結果がない() {
        Booking noImpact = amending(AmendmentImpact.NONE);
        AmendmentRequest cancellation = new AmendmentRequest(
                2, AmendmentKind.CANCELLATION, AmendmentStatus.PENDING, "取消し", SHIPPER_USER, REQUESTED_AT);

        assertThat(noImpact.outcomeOf(noImpact.findAmendmentRequest(1).orElseThrow()))
                .isEmpty();
        assertThat(noImpact.outcomeOf(cancellation)).isEmpty();
    }

    private static Booking assigned(Booking amending) {
        return ((RouteReassignmentChange.Changed) amending.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .booking();
    }

    private static Booking amending(AmendmentImpact impact) {
        Booking requested = Booking.reconstitute(
                ID,
                TRACKING_NUMBER,
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                confirmed().versions(),
                1,
                List.of(new AmendmentRequest(
                        1, AmendmentKind.CHANGE, AmendmentStatus.PENDING, "申請", SHIPPER_USER, REQUESTED_AT)));
        return ((AmendmentDecisionResult.Decided) requested.approveChange(1, DECIDER, DECIDED_AT, "受ける", impact))
                .booking();
    }

    private static Booking confirmed() {
        return Booking.confirm(ID, allConditions(), terms(), TRACKING_NUMBER, SALES, CONFIRMED_AT)
                .booking();
    }
}
