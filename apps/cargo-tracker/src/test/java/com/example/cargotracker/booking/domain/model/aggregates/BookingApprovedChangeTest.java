package com.example.cargotracker.booking.domain.model.aggregates;

import static com.example.cargotracker.booking.domain.model.BookingFixture.SALES;
import static com.example.cargotracker.booking.domain.model.BookingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.booking.domain.model.BookingFixture.allConditions;
import static com.example.cargotracker.booking.domain.model.BookingFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.entities.BookingVersion;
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
 * 変更中の予約で「承認した変更」をどう選ぶかと、経路への影響の判定、結果の導き方の境界（締めのレビュー Release 1.2 の F-7・F-9。Bolt 124）。
 * 予約の状態（確定済み・変更中）と、承認した変更の影響（料金・経路・なし）の組み合わせを表にして確かめる。
 */
class BookingApprovedChangeTest {

    private static final BookingId ID = new BookingId(UUID.fromString("00000000-0000-0000-0000-0000000e0002"));
    private static final UUID SHIPPER_USER = UUID.fromString("00000000-0000-0000-0000-000000000301");
    private static final UUID DECIDER = UUID.fromString("00000000-0000-0000-0000-000000000201");
    private static final UUID DESIGNER = UUID.fromString("00000000-0000-0000-0000-000000000501");
    private static final UtcInstant CONFIRMED_AT = new UtcInstant(Instant.parse("2026-10-07T07:00:00Z"));
    private static final UtcInstant REQUESTED_AT = new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"));
    private static final UtcInstant DECIDED_AT = new UtcInstant(Instant.parse("2026-10-09T02:00:00Z"));
    private static final UtcInstant REASSIGNED_AT = new UtcInstant(Instant.parse("2026-10-12T00:00:00Z"));
    private static final UtcInstant COMMITTED_AT = new UtcInstant(Instant.parse("2026-10-13T00:00:00Z"));
    private static final UtcInstant SECOND_REQUESTED_AT = new UtcInstant(Instant.parse("2026-10-14T01:00:00Z"));
    private static final UtcInstant SECOND_DECIDED_AT = new UtcInstant(Instant.parse("2026-10-14T02:00:00Z"));
    private static final UtcInstant SECOND_COMMITTED_AT = new UtcInstant(Instant.parse("2026-10-15T00:00:00Z"));
    private static final String CASE = "RC-2026-0001";

    @Test
    void 確定済みの予約は承認した変更の影響によらず経路に影響する変更中ではない() {
        Booking noImpact = decided(AmendmentImpact.NONE);

        assertThat(noImpact.amendmentAffectsRoute()).isFalse();
        assertThat(noImpact.routeAffectingAmendmentRequest()).isEmpty();
    }

    @Test
    void 変更中の予約は承認した変更が経路に影響するときだけ経路に影響する() {
        Booking route = decided(new AmendmentImpact(false, true));
        Booking both = decided(new AmendmentImpact(true, true));
        Booking priceOnly = decided(new AmendmentImpact(true, false));

        assertThat(route.amendmentAffectsRoute()).isTrue();
        assertThat(both.amendmentAffectsRoute()).isTrue();
        assertThat(priceOnly.amendmentAffectsRoute()).isFalse();
        assertThat(route.routeAffectingAmendmentRequest()).isPresent();
        assertThat(both.routeAffectingAmendmentRequest()).isPresent();
        assertThat(priceOnly.routeAffectingAmendmentRequest()).isEmpty();
    }

    @Test
    void 変更を確定すると経路に影響しなくなる() {
        Booking confirmed = ((AmendmentConfirmationResult.Confirmed)
                        assigned(decided(new AmendmentImpact(false, true))).confirmAmendment(DECIDER, COMMITTED_AT))
                .booking();

        assertThat(confirmed.amendmentAffectsRoute()).isFalse();
        assertThat(confirmed.routeAffectingAmendmentRequest()).isEmpty();
    }

    @Test
    void 経路の変更の後に料金だけの変更を承認すると_古い経路の申請をいまの申請として返さない() {
        Booking afterRoute = ((AmendmentConfirmationResult.Confirmed)
                        assigned(decided(new AmendmentImpact(false, true))).confirmAmendment(DECIDER, COMMITTED_AT))
                .booking();

        Booking priceOnlyNow = decideSecond(afterRoute, new AmendmentImpact(true, false));

        assertThat(priceOnlyNow.amendmentAffectsRoute()).isFalse();
        assertThat(priceOnlyNow.routeAffectingAmendmentRequest()).isEmpty();
        assertThat(priceOnlyNow.outstandingImpact()).contains(new AmendmentImpact(true, false));
    }

    @Test
    void 申請が_2_件あっても_前の申請の結果は後の申請の版に引きずられない() {
        Booking cancelled = ((AmendmentCancellationResult.Cancelled)
                        decided(new AmendmentImpact(true, false)).cancelAmendment(DECIDER, COMMITTED_AT))
                .booking();
        Booking second = assigned(decideSecond(cancelled, new AmendmentImpact(false, true)));
        Booking confirmedSecond = ((AmendmentConfirmationResult.Confirmed)
                        second.confirmAmendment(DECIDER, SECOND_COMMITTED_AT))
                .booking();

        assertThat(confirmedSecond.outcomeOf(
                        confirmedSecond.findAmendmentRequest(1).orElseThrow()))
                .contains(new AmendmentOutcome.Cancelled(COMMITTED_AT));
        assertThat(confirmedSecond.outcomeOf(
                        confirmedSecond.findAmendmentRequest(2).orElseThrow()))
                .contains(new AmendmentOutcome.Confirmed(
                        confirmedSecond.currentVersion().versionNo()));
    }

    @Test
    void 判断の時刻と同じ時刻の確定した版は結果に数える() {
        Booking base = decided(new AmendmentImpact(true, false));
        BookingVersion agreed = base.versions().get(0);
        BookingVersion sameInstant = new BookingVersion(3, agreed.terms(), DECIDER, DECIDED_AT);
        Booking booking = Booking.reconstitute(
                ID,
                TRACKING_NUMBER,
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                List.of(agreed, base.versions().get(1), sameInstant),
                base.aggregateVersion(),
                base.amendmentRequests());

        assertThat(booking.outcomeOf(booking.findAmendmentRequest(1).orElseThrow()))
                .contains(new AmendmentOutcome.Cancelled(DECIDED_AT));
    }

    @Test
    void 前の版も確定済みで経路版だけが違う確定した版は結果にしない() {
        Booking base = decided(new AmendmentImpact(true, false));
        BookingVersion first = base.versions().get(0);
        BookingVersion redesigned = new BookingVersion(
                2,
                first.terms().withRouteVersionNo(2),
                DESIGNER,
                new UtcInstant(Instant.parse("2026-10-10T00:00:00Z")));
        Booking booking = Booking.reconstitute(
                ID,
                TRACKING_NUMBER,
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                List.of(first, redesigned),
                base.aggregateVersion(),
                base.amendmentRequests());

        assertThat(booking.outcomeOf(booking.findAmendmentRequest(1).orElseThrow()))
                .isEmpty();
    }

    private static Booking assigned(Booking amending) {
        return ((RouteReassignmentChange.Changed) amending.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .booking();
    }

    /** 申請 1 を承認した予約。影響があれば変更中になる。 */
    private static Booking decided(AmendmentImpact impact) {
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

    /** 確定済みの予約に、申請 2 を足して承認する。 */
    private static Booking decideSecond(Booking afterFirst, AmendmentImpact impact) {
        Booking requested = ((AmendmentRequestResult.Accepted)
                        afterFirst.requestAmendment(AmendmentKind.CHANGE, "次の申請", SHIPPER_USER, SECOND_REQUESTED_AT))
                .booking();
        return ((AmendmentDecisionResult.Decided) requested.approveChange(2, DECIDER, SECOND_DECIDED_AT, "受ける", impact))
                .booking();
    }

    private static Booking confirmed() {
        return Booking.confirm(ID, allConditions(), terms(), TRACKING_NUMBER, SALES, CONFIRMED_AT)
                .booking();
    }
}
