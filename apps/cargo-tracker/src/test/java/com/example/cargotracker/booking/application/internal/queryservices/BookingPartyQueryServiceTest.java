package com.example.cargotracker.booking.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.interfaces.api.BookingParties;
import com.example.cargotracker.booking.interfaces.api.internal.BookingPartyQueryAdapter;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 予約の当事者の照会（US-19。W14 の Bolt 90）。追跡番号から、予約 ID と荷主企業・荷受人企業だけを返す。 */
class BookingPartyQueryServiceTest {

    private final InMemoryBookingRepository bookings = new InMemoryBookingRepository();
    private final BookingPartyQueryAdapter adapter =
            new BookingPartyQueryAdapter(new BookingPartyQueryService(bookings));
    private Booking booking;

    @BeforeEach
    void saveBooking() {
        booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        new UtcInstant(Instant.parse("2026-10-08T00:30:00Z")))
                .booking();
        bookings.save(booking, BookingFixture.SALES, BookingFixture.processedCommand(booking));
    }

    @Test
    void 追跡番号から予約の荷主企業と荷受人企業を返す() {
        assertThat(adapter.findByTrackingNumber(booking.trackingNumber().value()))
                .contains(new BookingParties(
                        booking.id().value(),
                        "CTABCDEFGH2345",
                        new CompanyId(BookingFixture.SHIPPER_COMPANY),
                        new CompanyId(BookingFixture.CONSIGNEE_COMPANY)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CTKMNPQRS67892", "abc", ""})
    void 存在しない追跡番号と形式の違う表記は空にする(String trackingNumber) {
        assertThat(adapter.findByTrackingNumber(trackingNumber)).isEmpty();
    }
}
