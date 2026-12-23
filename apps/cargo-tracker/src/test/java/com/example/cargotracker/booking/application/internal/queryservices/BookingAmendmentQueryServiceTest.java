package com.example.cargotracker.booking.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.booking.interfaces.api.BookingAmendmentState;
import com.example.cargotracker.booking.interfaces.api.internal.BookingAmendmentQueryAdapter;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 予約の変更中かどうかの照会（D-199 の H-3b。Bolt 107-3）。追跡番号から、変更中か・現在の合意の経路版番号だけを返す。 */
class BookingAmendmentQueryServiceTest {

    private final InMemoryBookingRepository bookings = new InMemoryBookingRepository();
    private final BookingAmendmentQueryAdapter adapter =
            new BookingAmendmentQueryAdapter(new BookingAmendmentQueryService(bookings));

    private Booking confirmed() {
        Booking booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")))
                .booking();
        bookings.save(booking, BookingFixture.SALES, BookingFixture.processedCommand(booking));
        return booking;
    }

    @Test
    void 確定済みの予約は変更中でなく_現在の合意の経路版番号を返す() {
        Booking booking = confirmed();

        assertThat(adapter.findByTrackingNumber(booking.trackingNumber().value()))
                .contains(new BookingAmendmentState(
                        false, booking.agreedVersion().terms().routeVersionNo(), false));
    }

    @Test
    void 変更中の予約は変更中として返す() {
        Booking booking = confirmed();
        Booking amending = Booking.reconstitute(
                booking.id(),
                booking.trackingNumber(),
                BookingStatus.AMENDING,
                TransportPhase.BEFORE_PICKUP,
                booking.versions(),
                booking.aggregateVersion(),
                List.of());
        bookings.update(amending, BookingFixture.SALES);

        assertThat(adapter.findByTrackingNumber(booking.trackingNumber().value()))
                .hasValueSatisfying(state -> assertThat(state.amending()).isTrue());
    }

    @Test
    void 存在しない追跡番号と形式の違う表記は空にする() {
        assertThat(adapter.findByTrackingNumber("CTKMNPQRS67892")).isEmpty();
        assertThat(adapter.findByTrackingNumber("abc")).isEmpty();
    }
}
