package com.example.cargotracker.booking.domain.model.aggregates;

import static com.example.cargotracker.booking.domain.model.BookingFixture.SALES;
import static com.example.cargotracker.booking.domain.model.BookingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.booking.domain.model.BookingFixture.allConditions;
import static com.example.cargotracker.booking.domain.model.BookingFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.domain.model.entities.BookingVersion;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 再設計で確定した新しい経路版の予約への割当て直し（US-08 AC1、B-INV-08。Bolt 84-2）。 */
class BookingRouteReassignmentTest {

    private static final BookingId ID = new BookingId(UUID.fromString("00000000-0000-0000-0000-0000000e0001"));
    private static final UUID DESIGNER = UUID.fromString("00000000-0000-0000-0000-000000000501");
    private static final UtcInstant CONFIRMED_AT = new UtcInstant(Instant.parse("2026-10-07T07:00:00Z"));
    private static final UtcInstant REASSIGNED_AT = new UtcInstant(Instant.parse("2026-10-12T00:00:00Z"));
    private static final String CASE = "RC-2026-0001";

    @Test
    void 確定済みの予約は新しい経路版を指す確定済みの予約版が足され前の版は残る() {
        Booking booking = confirmed();

        RouteReassignmentChange change = booking.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT);

        assertThat(change).isInstanceOfSatisfying(RouteReassignmentChange.Changed.class, changed -> {
            Booking after = changed.booking();
            assertThat(after.versions()).hasSize(2);
            assertThat(after.versions().getFirst()).isEqualTo(booking.currentVersion());
            BookingVersion agreed = after.agreedVersion();
            assertThat(agreed.versionNo()).isEqualTo(2);
            assertThat(agreed.agreed()).isTrue();
            assertThat(agreed.confirmedBy()).isEqualTo(DESIGNER);
            assertThat(agreed.committedAt()).isEqualTo(REASSIGNED_AT);
            assertThat(agreed.terms()).isEqualTo(terms().withRouteVersionNo(2));
            assertThat(after.status()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(after.aggregateVersion()).isEqualTo(booking.aggregateVersion());
        });
    }

    @Test
    void 集荷後の輸送中の予約にも新しい予約版を足す() {
        Booking inTransit = ((TransportPhaseChange.Changed) confirmed().recordPickup()).booking();

        RouteReassignmentChange change = inTransit.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT);

        assertThat(change).isInstanceOfSatisfying(RouteReassignmentChange.Changed.class, changed -> {
            assertThat(changed.booking().status()).isEqualTo(BookingStatus.IN_TRANSIT);
            assertThat(changed.booking().agreedVersion().terms().routeVersionNo())
                    .isEqualTo(2);
        });
    }

    @Test
    void 同じ新しい経路版の再配信は何もしない() {
        Booking after = ((RouteReassignmentChange.Changed)
                        confirmed().reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .booking();

        assertThat(after.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .isEqualTo(new RouteReassignmentChange.Unchanged());
    }

    @Test
    void 現在の合意の経路版が前の版と違えば割り当てない() {
        assertThat(confirmed().reassignRoute(CASE, 2, 3, DESIGNER, REASSIGNED_AT))
                .isEqualTo(new RouteReassignmentChange.Refused(RouteReassignmentRefusal.PREVIOUS_VERSION_MISMATCH));
        assertThat(confirmed().reassignRoute("RC-2026-0002", 1, 2, DESIGNER, REASSIGNED_AT))
                .isEqualTo(new RouteReassignmentChange.Refused(RouteReassignmentRefusal.PREVIOUS_VERSION_MISMATCH));
    }

    @ParameterizedTest
    @CsvSource({
        "CANCELLED, BEFORE_PICKUP, BOOKING_CANCELLED",
        "COMPLETED, COMPLETED, BOOKING_COMPLETED",
        "AMENDING, BEFORE_PICKUP, BOOKING_UNDER_AMENDMENT"
    })
    void 取消済み_完了_変更中の予約には割り当てない(BookingStatus status, TransportPhase phase, RouteReassignmentRefusal reason) {
        Booking booking = Booking.reconstitute(
                ID, TRACKING_NUMBER, status, phase, confirmed().versions(), 1, List.of());

        assertThat(booking.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .isEqualTo(new RouteReassignmentChange.Refused(reason));
    }

    @Test
    void 予約の変更の承認による再設計の確定は_変更中でない予約には割り当てない() {
        assertThat(confirmed().reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT, true))
                .isEqualTo(new RouteReassignmentChange.Refused(RouteReassignmentRefusal.AMENDMENT_NOT_PENDING));
    }

    @Test
    void 予約の変更の承認による再設計の確定でも_すでに同じ経路版なら何もしない() {
        Booking after = ((RouteReassignmentChange.Changed)
                        confirmed().reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .booking();

        assertThat(after.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT, true))
                .isEqualTo(new RouteReassignmentChange.Unchanged());
    }

    @Test
    void 予約の変更の承認による再設計でない確定は_従来どおり変更中でない予約に割り当てる() {
        assertThat(confirmed().reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT, false))
                .isInstanceOf(RouteReassignmentChange.Changed.class);
    }

    private static Booking confirmed() {
        return Booking.confirm(ID, allConditions(), terms(), TRACKING_NUMBER, SALES, CONFIRMED_AT)
                .booking();
    }
}
