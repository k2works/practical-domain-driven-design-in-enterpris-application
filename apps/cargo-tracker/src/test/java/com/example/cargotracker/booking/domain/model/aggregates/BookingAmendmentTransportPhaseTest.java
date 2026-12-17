package com.example.cargotracker.booking.domain.model.aggregates;

import static com.example.cargotracker.booking.domain.model.BookingFixture.SALES;
import static com.example.cargotracker.booking.domain.model.BookingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.booking.domain.model.BookingFixture.allConditions;
import static com.example.cargotracker.booking.domain.model.BookingFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhaseRefusal;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 変更中の予約に届いた集荷・引渡しの通知（US-05 AC4、B-INV-08。Bolt 101-2、CP-5）。通知は受けて予約の段だけを進め、状態は変更中のままにする。
 * 変更を確定または取りやめて確定済みに戻るときは、段から状態（確定済み・輸送中・完了）を導く。
 */
class BookingAmendmentTransportPhaseTest {

    private static final BookingId ID = new BookingId(UUID.fromString("00000000-0000-0000-0000-0000000e0001"));
    private static final UUID SHIPPER_USER = UUID.fromString("00000000-0000-0000-0000-000000000301");
    private static final UUID DECIDER = UUID.fromString("00000000-0000-0000-0000-000000000201");
    private static final UtcInstant CONFIRMED_AT = new UtcInstant(Instant.parse("2026-10-07T07:00:00Z"));
    private static final UtcInstant REQUESTED_AT = new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"));
    private static final UtcInstant DECIDED_AT = new UtcInstant(Instant.parse("2026-10-09T02:00:00Z"));
    private static final UtcInstant LATER = new UtcInstant(Instant.parse("2026-10-13T00:00:00Z"));

    @Test
    void 変更中に集荷を受けると段だけ進み状態は変更中のまま() {
        Booking amending = amending();

        TransportPhaseChange change = amending.recordPickup();

        assertThat(change).isInstanceOfSatisfying(TransportPhaseChange.Changed.class, changed -> {
            assertThat(changed.booking().status()).isEqualTo(BookingStatus.AMENDING);
            assertThat(changed.booking().transportPhase()).isEqualTo(TransportPhase.AFTER_PICKUP);
            assertThat(changed.booking().versions()).isEqualTo(amending.versions());
        });
    }

    @Test
    void 変更中に引渡しを受けても段だけ進み状態は変更中のまま() {
        TransportPhaseChange change = amending().recordDelivery();

        assertThat(change).isInstanceOfSatisfying(TransportPhaseChange.Changed.class, changed -> {
            assertThat(changed.booking().status()).isEqualTo(BookingStatus.AMENDING);
            assertThat(changed.booking().transportPhase()).isEqualTo(TransportPhase.COMPLETED);
        });
    }

    @Test
    void 変更中に同じ通知が再び届いても何もせず段は戻らない() {
        Booking pickedUp = ((TransportPhaseChange.Changed) amending().recordPickup()).booking();
        Booking delivered = ((TransportPhaseChange.Changed) pickedUp.recordDelivery()).booking();

        assertThat(pickedUp.recordPickup()).isInstanceOf(TransportPhaseChange.Unchanged.class);
        assertThat(delivered.recordPickup()).as("後から届いた古い集荷は記録済み").isInstanceOf(TransportPhaseChange.Unchanged.class);
        assertThat(delivered.recordDelivery()).isInstanceOf(TransportPhaseChange.Unchanged.class);
    }

    @Test
    void 集荷の後に変更を確定すると輸送中に戻る() {
        Booking pickedUp = ((TransportPhaseChange.Changed) amending().recordPickup()).booking();

        Booking confirmed =
                ((AmendmentConfirmationResult.Confirmed) resolved(pickedUp).confirmAmendment(DECIDER, LATER)).booking();

        assertThat(confirmed.status()).isEqualTo(BookingStatus.IN_TRANSIT);
        assertThat(confirmed.transportPhase()).isEqualTo(TransportPhase.AFTER_PICKUP);
    }

    @Test
    void 集荷の後に変更を取りやめると輸送中に戻る() {
        Booking pickedUp = ((TransportPhaseChange.Changed) amending().recordPickup()).booking();

        Booking cancelled =
                ((AmendmentCancellationResult.Cancelled) pickedUp.cancelAmendment(DECIDER, LATER)).booking();

        assertThat(cancelled.status()).isEqualTo(BookingStatus.IN_TRANSIT);
        assertThat(cancelled.transportPhase()).isEqualTo(TransportPhase.AFTER_PICKUP);
    }

    @Test
    void 引渡しの後に変更を確定しても取りやめても完了に戻る() {
        Booking delivered = ((TransportPhaseChange.Changed) amending().recordDelivery()).booking();

        Booking confirmed = ((AmendmentConfirmationResult.Confirmed)
                        resolved(delivered).confirmAmendment(DECIDER, LATER))
                .booking();
        Booking cancelled =
                ((AmendmentCancellationResult.Cancelled) delivered.cancelAmendment(DECIDER, LATER)).booking();

        assertThat(confirmed.status()).isEqualTo(BookingStatus.COMPLETED);
        assertThat(cancelled.status()).isEqualTo(BookingStatus.COMPLETED);
    }

    @Test
    void 集荷がなければ今までどおり確定済みに戻る() {
        Booking confirmed = ((AmendmentConfirmationResult.Confirmed)
                        resolved(amending()).confirmAmendment(DECIDER, LATER))
                .booking();

        assertThat(confirmed.status()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void 取消済みの予約は今までどおり通知を記録しない() {
        Booking cancelled = Booking.reconstitute(
                ID,
                TRACKING_NUMBER,
                BookingStatus.CANCELLED,
                TransportPhase.BEFORE_PICKUP,
                confirmed().versions(),
                1,
                List.of());

        assertThat(cancelled.recordPickup())
                .isEqualTo(new TransportPhaseChange.Refused(TransportPhaseRefusal.BOOKING_CANCELLED));
        assertThat(cancelled.recordDelivery())
                .isEqualTo(new TransportPhaseChange.Refused(TransportPhaseRefusal.BOOKING_CANCELLED));
    }

    private static Booking amending() {
        // 経路だけに影響する変更。確定するには、再設計で確定した経路版の割当て（resolved）が要る
        Booking requested = Booking.reconstitute(
                ID,
                TRACKING_NUMBER,
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                confirmed().versions(),
                1,
                List.of(new AmendmentRequest(
                        1, AmendmentKind.CHANGE, AmendmentStatus.PENDING, "申請", SHIPPER_USER, REQUESTED_AT)));
        return ((AmendmentDecisionResult.Decided)
                        requested.approveChange(1, DECIDER, DECIDED_AT, "受ける", new AmendmentImpact(false, true)))
                .booking();
    }

    /** 再設計で確定した新しい経路版を受けて、確定できる状態にする。 */
    private static Booking resolved(Booking amending) {
        return ((RouteReassignmentChange.Changed) amending.reassignRoute("RC-2026-0001", 1, 2, DECIDER, LATER))
                .booking();
    }

    private static Booking confirmed() {
        return Booking.confirm(ID, allConditions(), terms(), TRACKING_NUMBER, SALES, CONFIRMED_AT)
                .booking();
    }
}
