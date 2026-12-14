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
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 経路に影響する変更で変更中になった予約が、再設計で確定した経路版を受け、営業の確定で確定済みに戻る（US-05 AC4、B-INV-01・08。Bolt 99-1）。
 * 予約版は追記専用で、確定していない版は書き換えない。経路の対応済みは、最新の版の経路版が現在の合意と違うことで導く。
 */
class BookingAmendmentRouteConfirmationTest {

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
    void 経路に影響する変更中の予約に新しい経路版を割り当てると確定していない版が足され変更中のまま() {
        Booking amending = amending(new AmendmentImpact(false, true));

        RouteReassignmentChange change = amending.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT);

        assertThat(change).isInstanceOfSatisfying(RouteReassignmentChange.Changed.class, changed -> {
            Booking after = changed.booking();
            assertThat(after.status()).isEqualTo(BookingStatus.AMENDING);
            assertThat(after.versions()).hasSize(3);
            assertThat(after.versions().subList(0, 2)).isEqualTo(amending.versions());
            assertThat(after.currentVersion().versionNo()).isEqualTo(3);
            assertThat(after.currentVersion().agreed()).isFalse();
            assertThat(after.currentVersion().terms()).isEqualTo(terms().withRouteVersionNo(2));
            assertThat(after.agreedVersion().versionNo()).isEqualTo(1);
        });
    }

    @Test
    void 同じ新しい経路版の再配信は何もしない() {
        Booking assigned = assigned(amending(new AmendmentImpact(false, true)));

        assertThat(assigned.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .isEqualTo(new RouteReassignmentChange.Unchanged());
    }

    @Test
    void 割当ての後に再び再設計が確定したら確定していない版をもう一つ足す() {
        Booking assigned = assigned(amending(new AmendmentImpact(false, true)));

        RouteReassignmentChange change = assigned.reassignRoute(CASE, 2, 3, DESIGNER, REASSIGNED_AT);

        assertThat(change).isInstanceOfSatisfying(RouteReassignmentChange.Changed.class, changed -> {
            assertThat(changed.booking().versions()).hasSize(4);
            assertThat(changed.booking().currentVersion().terms().routeVersionNo())
                    .isEqualTo(3);
        });
    }

    @Test
    void 経路に影響しない変更中の予約には割り当てない() {
        assertThat(amending(new AmendmentImpact(true, false)).reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .isEqualTo(new RouteReassignmentChange.Refused(RouteReassignmentRefusal.BOOKING_UNDER_AMENDMENT));
    }

    @Test
    void 差し替え前の経路版が現在の合意とも最新の版とも違えば割り当てない() {
        assertThat(amending(new AmendmentImpact(false, true)).reassignRoute(CASE, 5, 6, DESIGNER, REASSIGNED_AT))
                .isEqualTo(new RouteReassignmentChange.Refused(RouteReassignmentRefusal.PREVIOUS_VERSION_MISMATCH));
    }

    @Test
    void 経路が替わっていない変更中の予約の確定は断る() {
        assertThat(amending(new AmendmentImpact(false, true)).confirmAmendment(DECIDER, COMMITTED_AT))
                .isEqualTo(new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.ROUTE_NOT_RESOLVED));
    }

    @Test
    void 経路が替わった変更中の予約を確定すると確定した版が足され確定済みに戻る() {
        Booking assigned = assigned(amending(new AmendmentImpact(false, true)));

        AmendmentConfirmationResult result = assigned.confirmAmendment(DECIDER, COMMITTED_AT);

        assertThat(result).isInstanceOfSatisfying(AmendmentConfirmationResult.Confirmed.class, confirmed -> {
            Booking after = confirmed.booking();
            assertThat(after.status()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(after.transportPhase()).isEqualTo(TransportPhase.BEFORE_PICKUP);
            assertThat(after.versions()).hasSize(4);
            assertThat(after.versions().subList(0, 3)).isEqualTo(assigned.versions());
            assertThat(after.agreedVersion().versionNo()).isEqualTo(4);
            assertThat(after.agreedVersion().confirmedBy()).isEqualTo(DECIDER);
            assertThat(after.agreedVersion().committedAt()).isEqualTo(COMMITTED_AT);
            assertThat(after.agreedVersion().terms()).isEqualTo(terms().withRouteVersionNo(2));
            assertThat(after.amendmentRequests()).isEqualTo(assigned.amendmentRequests());
            assertThat(after.checkAmendable()).isEmpty();
        });
    }

    @Test
    void 料金にも影響する変更は経路が替わっても確定を断る() {
        Booking assigned = assigned(amending(new AmendmentImpact(true, true)));

        assertThat(assigned.confirmAmendment(DECIDER, COMMITTED_AT))
                .isEqualTo(new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.PRICE_NOT_RESOLVED));
    }

    @Test
    void 料金だけに影響する変更は確定を断る() {
        assertThat(amending(new AmendmentImpact(true, false)).confirmAmendment(DECIDER, COMMITTED_AT))
                .isEqualTo(new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.PRICE_NOT_RESOLVED));
    }

    @Test
    void 変更中でない予約の確定は断る() {
        assertThat(confirmed().confirmAmendment(DECIDER, COMMITTED_AT))
                .isEqualTo(new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.NOT_UNDER_AMENDMENT));
    }

    @Test
    void 変更中の予約が持つ未対応の影響は経路の対応済みで変わる() {
        Booking amending = amending(new AmendmentImpact(false, true));

        assertThat(amending.outstandingImpact()).contains(new AmendmentImpact(false, true));
        assertThat(assigned(amending).outstandingImpact()).contains(AmendmentImpact.NONE);
        assertThat(confirmed().outstandingImpact()).isEmpty();
    }

    private static Booking assigned(Booking amending) {
        return ((RouteReassignmentChange.Changed) amending.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .booking();
    }

    private static Booking amending(AmendmentImpact impact) {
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

    private static Booking confirmed() {
        return Booking.confirm(ID, allConditions(), terms(), TRACKING_NUMBER, SALES, CONFIRMED_AT)
                .booking();
    }
}
