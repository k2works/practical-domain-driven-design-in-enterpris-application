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
 * 変更中の予約を、変更前の合意のまま確定済みに戻す（US-05 AC4 の取りやめ。Bolt 101-1、D-195）。予約版は追記専用で、確定していない版は
 * 消さない。{@code currentVersion()} は版の最後の 1 件を返すので、現在の合意の版の写しを、取りやめを確定した版として足す。
 */
class BookingAmendmentCancellationTest {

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
    private static final UtcInstant CANCELLED_AT = new UtcInstant(Instant.parse("2026-10-13T00:00:00Z"));
    private static final String CASE = "RC-2026-0001";

    @Test
    void 変更中の予約を取りやめると確定済みに戻り現在の版は変更前の合意の写しの確定版になる() {
        Booking amending = amending(new AmendmentImpact(true, false));

        AmendmentCancellationResult result = amending.cancelAmendment(DECIDER, CANCELLED_AT);

        assertThat(result).isInstanceOfSatisfying(AmendmentCancellationResult.Cancelled.class, cancelled -> {
            Booking after = cancelled.booking();
            assertThat(after.status()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(after.transportPhase()).isEqualTo(TransportPhase.BEFORE_PICKUP);
            assertThat(after.versions()).hasSize(amending.versions().size() + 1);
            assertThat(after.versions().subList(0, amending.versions().size())).isEqualTo(amending.versions());
            assertThat(after.currentVersion().versionNo())
                    .isEqualTo(amending.currentVersion().versionNo() + 1);
            assertThat(after.currentVersion().agreed()).isTrue();
            assertThat(after.currentVersion().confirmedBy()).isEqualTo(DECIDER);
            assertThat(after.currentVersion().terms())
                    .isEqualTo(amending.agreedVersion().terms());
            assertThat(after.agreedVersion()).isEqualTo(after.currentVersion());
        });
    }

    @Test
    void 再見積りの見積りを割り当てた後でも経路を割り当てた後でも取りやめられ条件は変更前のまま() {
        Booking both = amending(new AmendmentImpact(true, true));
        Booking assigned = ((QuotationReassignmentChange.Changed)
                        both.assignReapprovedQuotation(NEW_QUOTATION, NEW_APPROVER))
                .booking();
        Booking routeAssigned = ((RouteReassignmentChange.Changed)
                        assigned.reassignRoute(CASE, 1, 2, DESIGNER, REASSIGNED_AT))
                .booking();

        Booking after = ((AmendmentCancellationResult.Cancelled) routeAssigned.cancelAmendment(DECIDER, CANCELLED_AT))
                .booking();

        assertThat(after.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(after.currentVersion().terms().quotationId()).isEqualTo(QUOTATION);
        assertThat(after.currentVersion().terms().shipperApproverId()).isEqualTo(SHIPPER_APPROVER);
        assertThat(after.currentVersion().terms().routeVersionNo()).isEqualTo(1);
        assertThat(after.agreedQuotationId()).isEqualTo(QUOTATION);
        assertThat(after.outstandingImpact()).as("変更中でないので未対応の影響はない").isEmpty();
    }

    @Test
    void 変更中でない予約は取りやめられない() {
        assertThat(confirmed().cancelAmendment(DECIDER, CANCELLED_AT))
                .isEqualTo(new AmendmentCancellationResult.Refused(AmendmentCancellationRefusal.NOT_UNDER_AMENDMENT));
    }

    @Test
    void 取りやめても承認済みの申請の記録は書き換えない() {
        Booking amending = amending(new AmendmentImpact(true, false));

        Booking after =
                ((AmendmentCancellationResult.Cancelled) amending.cancelAmendment(DECIDER, CANCELLED_AT)).booking();

        assertThat(after.amendmentRequests()).isEqualTo(amending.amendmentRequests());
        assertThat(after.amendmentRequests().getFirst().status()).isEqualTo(AmendmentStatus.APPROVED);
    }

    @Test
    void 取りやめの後の予約は次の変更を申請できる() {
        Booking after = ((AmendmentCancellationResult.Cancelled)
                        amending(new AmendmentImpact(true, false)).cancelAmendment(DECIDER, CANCELLED_AT))
                .booking();

        assertThat(after.requestAmendment(AmendmentKind.CHANGE, "次の変更", SHIPPER_USER, REQUESTED_AT))
                .isInstanceOf(AmendmentRequestResult.Accepted.class);
        assertThat(after.requoteRefusal()).contains(AmendmentRequoteRefusal.NOT_UNDER_AMENDMENT);
        assertThat(after.confirmAmendment(DECIDER, CANCELLED_AT))
                .isEqualTo(new AmendmentConfirmationResult.Refused(AmendmentConfirmationRefusal.NOT_UNDER_AMENDMENT));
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
