package com.example.cargotracker.booking.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.acceptance.InMemoryBookingRepository;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.booking.interfaces.api.BookingAmendmentRequestNote;
import com.example.cargotracker.booking.interfaces.api.internal.BookingAmendmentRequestQueryAdapter;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 経路設計の画面に出す、承認した変更の申請の内容と理由の照会（D-200。Bolt 122）。経路に影響する変更として承認した申請だけを、変更中の予約から返す。
 */
class BookingAmendmentRequestQueryServiceTest {

    private static final UUID SHIPPER_USER = UUID.fromString("00000000-0000-0000-0000-000000000301");
    private static final UtcInstant REQUESTED_AT = new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"));
    private static final String DETAIL = "揚地を変えたい。\n理由: 荷受人の倉庫が移転した。";

    private final InMemoryBookingRepository bookings = new InMemoryBookingRepository();
    private final BookingAmendmentRequestQueryAdapter adapter =
            new BookingAmendmentRequestQueryAdapter(new BookingAmendmentRequestQueryService(bookings));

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

    private Booking approvedChange(AmendmentImpact impact) {
        Booking booking = confirmed();
        Booking requested = Booking.reconstitute(
                booking.id(),
                booking.trackingNumber(),
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                booking.versions(),
                booking.aggregateVersion(),
                List.of(new AmendmentRequest(
                        1, AmendmentKind.CHANGE, AmendmentStatus.PENDING, DETAIL, SHIPPER_USER, REQUESTED_AT)));
        Booking decided = ((AmendmentDecisionResult.Decided)
                        requested.approveChange(1, BookingFixture.SALES, REQUESTED_AT, "受ける", impact))
                .booking();
        bookings.update(decided, BookingFixture.SALES);
        return decided;
    }

    @Test
    void 経路に影響する変更を承認した変更中の予約は申請の番号と内容と時刻を返す() {
        Booking booking = approvedChange(new AmendmentImpact(false, true));
        var terms = booking.agreedVersion().terms();

        assertThat(adapter.findApprovedRouteChange(terms.transportRequestId(), terms.routingCaseNumber()))
                .contains(new BookingAmendmentRequestNote(1, DETAIL, REQUESTED_AT));
    }

    @Test
    void 料金だけに影響する変更は経路設計に伝えず空にする() {
        Booking booking = approvedChange(new AmendmentImpact(true, false));
        var terms = booking.agreedVersion().terms();

        assertThat(adapter.findApprovedRouteChange(terms.transportRequestId(), terms.routingCaseNumber()))
                .isEmpty();
    }

    @Test
    void 予約が合意している経路の案件と違う案件には返さない() {
        Booking booking = approvedChange(new AmendmentImpact(false, true));
        var terms = booking.agreedVersion().terms();

        assertThat(adapter.findApprovedRouteChange(terms.transportRequestId(), "RC-2099-9999"))
                .isEmpty();
    }

    @Test
    void 変更中でない予約と予約のない輸送要求には返さない() {
        Booking booking = confirmed();
        var terms = booking.agreedVersion().terms();

        assertThat(adapter.findApprovedRouteChange(terms.transportRequestId(), terms.routingCaseNumber()))
                .isEmpty();
        assertThat(adapter.findApprovedRouteChange(UUID.randomUUID(), terms.routingCaseNumber()))
                .isEmpty();
    }
}
