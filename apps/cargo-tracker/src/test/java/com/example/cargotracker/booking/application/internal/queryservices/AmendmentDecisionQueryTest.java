package com.example.cargotracker.booking.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.acceptance.InMemoryBookingSagaRepository;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 判断の画面の照会は担当企業の予約の申請だけを返し、担当の外とないものを区別して呼び手に渡す（Bolt 65）。 */
class AmendmentDecisionQueryTest {

    private final InMemoryBookingRepository bookings = new InMemoryBookingRepository();
    private final BookingQueryService service =
            new BookingQueryService(bookings, new InMemoryBookingSagaRepository(), null, Clock.systemUTC());
    private Booking booking;

    @BeforeEach
    void saveBooking() {
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-08T00:30:00Z"));
        Booking confirmed = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        at)
                .booking();
        booking = ((AmendmentRequestResult.Accepted)
                        confirmed.requestAmendment(AmendmentKind.CANCELLATION, "取消し", UUID.randomUUID(), at))
                .booking();
        bookings.save(booking, BookingFixture.SALES, BookingFixture.processedCommand(booking));
    }

    @Test
    void 担当企業の予約の申請を返す() {
        assertThat(page(booking.trackingNumber().value(), 1, booking.shipperCompanyId()))
                .isEqualTo(new AmendmentDecisionPage.Found(
                        booking, booking.amendmentRequests().getFirst()));
    }

    @Test
    void 担当の外は申請の有無を示さない() {
        CompanyId other = new CompanyId(UUID.randomUUID());

        assertThat(page(booking.trackingNumber().value(), 1, other)).isEqualTo(new AmendmentDecisionPage.OutOfScope());
        assertThat(page(booking.trackingNumber().value(), 9, other)).isEqualTo(new AmendmentDecisionPage.OutOfScope());
    }

    @Test
    void ない予約とない申請と形式の違う追跡番号は見つからないにする() {
        CompanyId assigned = booking.shipperCompanyId();

        assertThat(page(booking.trackingNumber().value(), 2, assigned)).isEqualTo(new AmendmentDecisionPage.NotFound());
        assertThat(page("CTKMNPQRS67892", 1, assigned)).isEqualTo(new AmendmentDecisionPage.NotFound());
        assertThat(page("abc", 1, assigned)).isEqualTo(new AmendmentDecisionPage.NotFound());
    }

    private AmendmentDecisionPage page(String trackingNumber, int requestNo, CompanyId assigned) {
        return service.amendmentDecision(
                trackingNumber,
                requestNo,
                new AuthenticatedActor(
                        new UserId(UUID.randomUUID()),
                        new CompanyId(UUID.randomUUID()),
                        Set.of(Role.SALES),
                        "営業",
                        "A 社",
                        Set.of(assigned)));
    }
}
