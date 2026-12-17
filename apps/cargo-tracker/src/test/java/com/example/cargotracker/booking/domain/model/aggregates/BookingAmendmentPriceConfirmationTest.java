package com.example.cargotracker.booking.domain.model.aggregates;

import static com.example.cargotracker.booking.domain.model.BookingFixture.QUOTATION;
import static com.example.cargotracker.booking.domain.model.BookingFixture.SALES;
import static com.example.cargotracker.booking.domain.model.BookingFixture.SHIPPER_APPROVER;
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
 * 料金に影響する変更で変更中になった予約が、再見積りの荷主の再承認（DE-04）を受け、営業の確定で確定済みに戻る（US-05 AC4、B-INV-01・08。
 * Bolt 100-2）。予約版は追記専用で、確定していない版は書き換えない。料金の対応済みは、最新の版の見積り ID が現在の合意と違うことで導く
 * （予約版は見積り番号を持たない）。
 */
class BookingAmendmentPriceConfirmationTest {

    private static final BookingId ID = new BookingId(UUID.fromString("00000000-0000-0000-0000-0000000e0001"));
    private static final UUID SHIPPER_USER = UUID.fromString("00000000-0000-0000-0000-000000000301");
    private static final UUID DECIDER = UUID.fromString("00000000-0000-0000-0000-000000000201");
    private static final UUID DESIGNER = UUID.fromString("00000000-0000-0000-0000-000000000501");
    private static final UUID NEW_QUOTATION = UUID.fromString("00000000-0000-0000-0000-00000000b002");
    private static final UUID NEW_APPROVER = UUID.fromString("00000000-0000-0000-0000-00000000d002");
    private static final UtcInstant CONFIRMED_AT = new UtcInstant(Instant.parse("2026-10-07T07:00:00Z"));
    private static final UtcInstant REQUESTED_AT = new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"));
    private static final UtcInstant DECIDED_AT = new UtcInstant(Instant.parse("2026-10-09T02:00:00Z"));
    private static final UtcInstant REASSIGNED_AT = new UtcInstant(Instant.parse("2026-10-12T00:00:00Z"));
    private static final UtcInstant COMMITTED_AT = new UtcInstant(Instant.parse("2026-10-13T00:00:00Z"));
    private static final String CASE = "RC-2026-0001";

    @Test
    void 料金に影響する変更中の予約に再承認された見積りを割り当てると確定していない版が足され変更中のまま() {
        Booking amending = amending(new AmendmentImpact(true, false));

        QuotationReassignmentChange change = amending.assignReapprovedQuotation(NEW_QUOTATION, NEW_APPROVER);

        assertThat(change).isInstanceOfSatisfying(QuotationReassignmentChange.Changed.class, changed -> {
            Booking after = changed.booking();
            assertThat(after.status()).isEqualTo(BookingStatus.AMENDING);
            assertThat(after.versions()).hasSize(3);
            assertThat(after.versions().subList(0, 2)).isEqualTo(amending.versions());
            assertThat(after.currentVersion().versionNo()).isEqualTo(3);
            assertThat(after.currentVersion().agreed()).isFalse();
            assertThat(after.currentVersion().terms())
                    .isEqualTo(terms().withReapprovedQuotation(NEW_QUOTATION, NEW_APPROVER));
            assertThat(after.agreedVersion().versionNo()).isEqualTo(1);
            assertThat(after.agreedVersion().terms().quotationId()).isEqualTo(QUOTATION);
        });
    }

    @Test
    void 同じ見積りの再配信と現在の合意の見積りの配信は何もしない() {
        Booking assigned = assigned(amending(new AmendmentImpact(true, false)));

        assertThat(assigned.assignReapprovedQuotation(NEW_QUOTATION, NEW_APPROVER))
                .isEqualTo(new QuotationReassignmentChange.Unchanged());
        assertThat(amending(new AmendmentImpact(true, false)).assignReapprovedQuotation(QUOTATION, SHIPPER_APPROVER))
                .isEqualTo(new QuotationReassignmentChange.Unchanged());
    }

    @Test
    void 変更中でない予約と料金に影響しない変更中の予約には割り当てない() {
        assertThat(confirmed().assignReapprovedQuotation(NEW_QUOTATION, NEW_APPROVER))
                .isEqualTo(new QuotationReassignmentChange.Refused(QuotationReassignmentRefusal.NOT_UNDER_AMENDMENT));
        assertThat(amending(new AmendmentImpact(false, true)).assignReapprovedQuotation(NEW_QUOTATION, NEW_APPROVER))
                .isEqualTo(new QuotationReassignmentChange.Refused(QuotationReassignmentRefusal.PRICE_NOT_AFFECTED));
    }

    @Test
    void 料金だけに影響する変更は再承認された見積りを受ければ確定できる() {
        Booking assigned = assigned(amending(new AmendmentImpact(true, false)));

        AmendmentConfirmationResult result = assigned.confirmAmendment(DECIDER, COMMITTED_AT);

        assertThat(result).isInstanceOfSatisfying(AmendmentConfirmationResult.Confirmed.class, confirmed -> {
            Booking after = confirmed.booking();
            assertThat(after.status()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(after.versions()).hasSize(4);
            assertThat(after.versions().subList(0, 3)).isEqualTo(assigned.versions());
            assertThat(after.agreedVersion().versionNo()).isEqualTo(4);
            assertThat(after.agreedVersion().confirmedBy()).isEqualTo(DECIDER);
            assertThat(after.agreedVersion().terms().quotationId()).isEqualTo(NEW_QUOTATION);
            assertThat(after.agreedVersion().terms().shipperApproverId()).isEqualTo(NEW_APPROVER);
            assertThat(after.agreedVersion().terms().routeVersionNo()).isEqualTo(1);
            assertThat(after.quotationNo()).as("予約が最初に確定した見積りの番号").isEqualTo(terms().quotationNo());
        });
    }

    @Test
    void 料金の再承認を受ける前の確定は断る() {
        assertThat(amending(new AmendmentImpact(true, false)).confirmAmendment(DECIDER, COMMITTED_AT))
                .isEqualTo(new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.PRICE_NOT_RESOLVED));
    }

    @Test
    void 料金と経路の両方に影響する変更は両方がそろって初めて確定できる() {
        Booking both = amending(new AmendmentImpact(true, true));
        Booking priceOnly = assigned(both);
        Booking routeOnly = routeAssigned(both);

        assertThat(priceOnly.confirmAmendment(DECIDER, COMMITTED_AT))
                .isEqualTo(new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.ROUTE_NOT_RESOLVED));
        assertThat(routeOnly.confirmAmendment(DECIDER, COMMITTED_AT))
                .isEqualTo(new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.PRICE_NOT_RESOLVED));
        // 経路が先でも、見積りが先でも、そろえば確定できる
        assertThat(assigned(routeOnly).confirmAmendment(DECIDER, COMMITTED_AT))
                .isInstanceOfSatisfying(AmendmentConfirmationResult.Confirmed.class, confirmed -> {
                    assertThat(confirmed.booking().agreedVersion().terms().quotationId())
                            .isEqualTo(NEW_QUOTATION);
                    assertThat(confirmed.booking().agreedVersion().terms().routeVersionNo())
                            .isEqualTo(2);
                });
        assertThat(routeAssigned(priceOnly).confirmAmendment(DECIDER, COMMITTED_AT))
                .isInstanceOfSatisfying(AmendmentConfirmationResult.Confirmed.class, confirmed -> {
                    assertThat(confirmed.booking().agreedVersion().terms().quotationId())
                            .isEqualTo(NEW_QUOTATION);
                    assertThat(confirmed.booking().agreedVersion().terms().routeVersionNo())
                            .isEqualTo(2);
                });
    }

    @Test
    void 変更中の予約が持つ未対応の影響は料金の対応済みで変わる() {
        Booking amending = amending(new AmendmentImpact(true, false));

        assertThat(amending.outstandingImpact()).contains(new AmendmentImpact(true, false));
        assertThat(assigned(amending).outstandingImpact()).contains(AmendmentImpact.NONE);
    }

    @Test
    void 再見積りの依頼は料金が未対応で経路の対応が済んでいるときだけ受ける() {
        assertThat(amending(new AmendmentImpact(true, false)).requoteRefusal()).isEmpty();
        assertThat(routeAssigned(amending(new AmendmentImpact(true, true))).requoteRefusal())
                .isEmpty();
        assertThat(amending(new AmendmentImpact(true, true)).requoteRefusal())
                .contains(AmendmentRequoteRefusal.ROUTE_NOT_RESOLVED);
        assertThat(amending(new AmendmentImpact(false, true)).requoteRefusal())
                .contains(AmendmentRequoteRefusal.NO_PRICE_REQUOTE_NEEDED);
        assertThat(assigned(amending(new AmendmentImpact(true, false))).requoteRefusal())
                .contains(AmendmentRequoteRefusal.NO_PRICE_REQUOTE_NEEDED);
        assertThat(confirmed().requoteRefusal()).contains(AmendmentRequoteRefusal.NOT_UNDER_AMENDMENT);
    }

    @Test
    void 再見積りで置き換える見積りは現在の合意の予約版の見積りで再見積りの後も新しい合意を指す() {
        Booking amending = amending(new AmendmentImpact(true, false));
        assertThat(amending.agreedQuotationId()).isEqualTo(QUOTATION);

        Booking confirmed = ((AmendmentConfirmationResult.Confirmed)
                        assigned(amending).confirmAmendment(DECIDER, COMMITTED_AT))
                .booking();

        assertThat(confirmed.agreedQuotationId()).isEqualTo(NEW_QUOTATION);
    }

    private static Booking assigned(Booking amending) {
        return ((QuotationReassignmentChange.Changed) amending.assignReapprovedQuotation(NEW_QUOTATION, NEW_APPROVER))
                .booking();
    }

    private static Booking routeAssigned(Booking amending) {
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
