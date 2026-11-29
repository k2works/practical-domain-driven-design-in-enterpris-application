package com.example.cargotracker.booking.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.acceptance.InMemoryBookingSagaRepository;
import com.example.cargotracker.booking.application.sagas.BookingSaga;
import com.example.cargotracker.booking.application.sagas.BookingSagaStatus;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** C-07 の照会は荷主企業の予約だけを返し、他社の予約と存在しない予約を区別して呼び手に渡す（BR-07。Bolt 64）。 */
class CustomerBookingDetailQueryTest {

    private static final UtcInstant AT = new UtcInstant(Instant.parse("2026-10-08T00:30:00Z"));

    private final InMemoryBookingRepository bookings = new InMemoryBookingRepository();
    private final InMemoryBookingSagaRepository sagas = new InMemoryBookingSagaRepository();
    private final CustomerBookingQueryService service = new CustomerBookingQueryService(bookings, sagas);
    private Booking booking;

    @BeforeEach
    void saveBooking() {
        booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        AT)
                .booking();
        bookings.save(booking, BookingFixture.SALES, BookingFixture.processedCommand(booking));
        sagas.save(BookingSaga.start(booking.id(), booking.trackingNumber(), AT));
    }

    @Test
    void 自社の予約は追跡の開始の状態とあわせて返す() {
        assertThat(service.detail(booking.trackingNumber().value(), booking.shipperCompanyId()))
                .isEqualTo(new CustomerBookingPage.Found(booking, BookingSagaStatus.IN_PROGRESS));
    }

    @Test
    void 他社の予約は担当範囲の外にする() {
        assertThat(service.detail(booking.trackingNumber().value(), new CompanyId(UUID.randomUUID())))
                .isEqualTo(new CustomerBookingPage.OutOfScope());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CTKMNPQRS67892", "abc", ""})
    void 存在しない追跡番号と形式の違う表記は見つからないにする(String trackingNumber) {
        assertThat(service.detail(trackingNumber, booking.shipperCompanyId()))
                .isEqualTo(new CustomerBookingPage.NotFound());
    }
}
