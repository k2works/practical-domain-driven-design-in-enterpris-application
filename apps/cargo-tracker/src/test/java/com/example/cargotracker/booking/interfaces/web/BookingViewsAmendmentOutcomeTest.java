package com.example.cargotracker.booking.interfaces.web;

import static com.example.cargotracker.booking.domain.model.BookingFixture.SALES;
import static com.example.cargotracker.booking.domain.model.BookingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.booking.domain.model.BookingFixture.allConditions;
import static com.example.cargotracker.booking.domain.model.BookingFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.application.internal.queryservices.BookingDetail;
import com.example.cargotracker.booking.application.sagas.BookingSagaStatus;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentCancellationResult;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentConfirmationResult;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.RouteReassignmentChange;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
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
 * 承認した変更の結果（確定・取りやめ）の表示（D-201。Bolt 120）。荷主（C-07）と社内（S-24）の申請の表示は同じ部品を使う。確定した変更は
 * 「承認（変更を確定。予約版 N）」、取りやめた変更は「承認（変更を取りやめ。日時）」と示し、済んだ「必要な対応」は出さない。変更中のあいだは
 * 今までどおり「承認」と必要な対応を示す。
 */
class BookingViewsAmendmentOutcomeTest {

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
    void 変更中のあいだは承認のままで必要な対応を示す() {
        Booking amending = amending(new AmendmentImpact(false, true));

        BookingViews.AmendmentView customer = BookingViews.customerDetail(amending, BookingSagaStatus.COMPLETED)
                .amendments()
                .getFirst();
        BookingViews.AmendmentView staff = BookingViews.detail(new BookingDetail(amending, BookingSagaStatus.COMPLETED))
                .amendments()
                .getFirst();

        assertThat(customer.status()).isEqualTo("承認");
        assertThat(customer.needs()).containsExactly("経路の再設計が必要です");
        assertThat(staff.status()).isEqualTo("承認");
        assertThat(staff.needs()).containsExactly("経路の再設計が必要です");
    }

    @Test
    void 確定した変更は荷主にも社内にも確定と予約版を示し必要な対応を出さない() {
        Booking confirmed = ((AmendmentConfirmationResult.Confirmed)
                        assigned(amending(new AmendmentImpact(false, true))).confirmAmendment(DECIDER, COMMITTED_AT))
                .booking();

        BookingViews.AmendmentView customer = BookingViews.customerDetail(confirmed, BookingSagaStatus.COMPLETED)
                .amendments()
                .getFirst();
        BookingViews.AmendmentView staff = BookingViews.detail(
                        new BookingDetail(confirmed, BookingSagaStatus.COMPLETED))
                .amendments()
                .getFirst();

        assertThat(customer.status()).isEqualTo("承認（変更を確定。予約版 4）");
        assertThat(customer.needs()).isEmpty();
        assertThat(staff.status()).isEqualTo("承認（変更を確定。予約版 4）");
        assertThat(staff.needs()).isEmpty();
    }

    @Test
    void 取りやめた変更は荷主にも社内にも取りやめと日時を示し必要な対応を出さない() {
        Booking cancelled = ((AmendmentCancellationResult.Cancelled)
                        amending(new AmendmentImpact(true, false)).cancelAmendment(DECIDER, COMMITTED_AT))
                .booking();

        BookingViews.AmendmentView customer = BookingViews.customerDetail(cancelled, BookingSagaStatus.COMPLETED)
                .amendments()
                .getFirst();
        BookingViews.AmendmentView staff = BookingViews.detail(
                        new BookingDetail(cancelled, BookingSagaStatus.COMPLETED))
                .amendments()
                .getFirst();

        assertThat(customer.status()).isEqualTo("承認（変更を取りやめ。2026-10-13 09:00 Asia/Tokyo（UTC+09:00））");
        assertThat(customer.needs()).isEmpty();
        assertThat(staff.status()).startsWith("承認（変更を取りやめ。2026-10-13 09:00 Asia/Tokyo（UTC+09:00）");
        assertThat(staff.needs()).isEmpty();
    }

    /** 必要な対応は手順の順（経路の再設計、その後に再見積り）に並べる（D-203。Bolt 121-1）。 */
    @Test
    void 料金と経路の両方に影響する変更の必要な対応は経路が先で料金が後() {
        Booking both = amending(new AmendmentImpact(true, true));

        assertThat(BookingViews.customerDetail(both, BookingSagaStatus.COMPLETED)
                        .amendments()
                        .getFirst()
                        .needs())
                .containsExactly("経路の再設計が必要です", "再見積りと荷主の再承認が必要です");
        assertThat(BookingViews.detail(new BookingDetail(both, BookingSagaStatus.COMPLETED))
                        .confirmation()
                        .outstanding())
                .containsExactly("経路の再設計の確定", "料金の再見積りと荷主の再承認");
    }

    private static Booking assigned(Booking amending) {
        return ((RouteReassignmentChange.Changed) amending.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .booking();
    }

    private static Booking amending(AmendmentImpact impact) {
        Booking confirmed = Booking.confirm(ID, allConditions(), terms(), TRACKING_NUMBER, SALES, CONFIRMED_AT)
                .booking();
        Booking requested = Booking.reconstitute(
                ID,
                TRACKING_NUMBER,
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                confirmed.versions(),
                1,
                List.of(new AmendmentRequest(
                        1, AmendmentKind.CHANGE, AmendmentStatus.PENDING, "申請", SHIPPER_USER, REQUESTED_AT)));
        return ((AmendmentDecisionResult.Decided) requested.approveChange(1, DECIDER, DECIDED_AT, "受ける", impact))
                .booking();
    }
}
