package com.example.cargotracker.booking.interfaces.api.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.application.internal.commandservices.RouteReassignmentCommandService;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.interfaces.api.RouteReassignmentReceipt;
import com.example.cargotracker.booking.interfaces.api.RouteReassignmentRequest;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 予約の公開 API の経路の割当て直し（US-08 AC1、B-INV-08。Bolt 84-2）。 */
class RouteReassignmentAdapterTest {

    private static final UUID DESIGNER = UUID.fromString("00000000-0000-0000-0000-000000000501");
    private static final UtcInstant AT = new UtcInstant(Instant.parse("2026-10-12T00:00:00Z"));

    private final InMemoryBookingRepository bookings = new InMemoryBookingRepository();
    private final RouteReassignmentAdapter adapter =
            new RouteReassignmentAdapter(new RouteReassignmentCommandService(bookings));

    @Test
    void 新しい経路版を割り当て_もう一度は何もしない() {
        Booking booking = saved();

        assertThat(adapter.reassign(request(BookingFixture.QUOTATION, 1, 2)))
                .isEqualTo(new RouteReassignmentReceipt.Reassigned());
        assertThat(adapter.reassign(request(BookingFixture.QUOTATION, 1, 2)))
                .isEqualTo(new RouteReassignmentReceipt.AlreadyReassigned());

        Booking after = bookings.findByTrackingNumber(booking.trackingNumber()).orElseThrow();
        assertThat(after.versions()).hasSize(2);
        assertThat(after.agreedVersion().terms().routeVersionNo()).isEqualTo(2);
        assertThat(bookings.updatedBy(after.id())).isEqualTo(DESIGNER);
    }

    @Test
    void 割り当てなかった理由を公開APIの理由の名前で返す() {
        saved();

        assertThat(adapter.reassign(request(UUID.randomUUID(), 1, 2)))
                .isEqualTo(new RouteReassignmentReceipt.NotReassigned(
                        RouteReassignmentReceipt.NotReassigned.BOOKING_NOT_FOUND));
        assertThat(adapter.reassign(request(BookingFixture.QUOTATION, 2, 3)))
                .isEqualTo(new RouteReassignmentReceipt.NotReassigned(
                        RouteReassignmentReceipt.NotReassigned.PREVIOUS_VERSION_MISMATCH));
        assertThat(bookings.findAll().getFirst().versions()).hasSize(1);
    }

    private Booking saved() {
        Booking booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-07T07:00:00Z")))
                .booking();
        bookings.save(booking, BookingFixture.SALES, BookingFixture.processedCommand(booking));
        return booking;
    }

    private static RouteReassignmentRequest request(UUID quotationId, int previous, int routeVersionNo) {
        return new RouteReassignmentRequest(quotationId, "RC-2026-0001", previous, routeVersionNo, DESIGNER, AT);
    }
}
