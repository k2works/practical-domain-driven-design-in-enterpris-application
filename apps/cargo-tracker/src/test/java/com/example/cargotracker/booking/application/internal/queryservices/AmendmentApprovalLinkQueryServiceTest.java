package com.example.cargotracker.booking.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.application.internal.outboundservices.acl.QuotationApprovalTargets;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.entities.BookingVersion;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.quotation.interfaces.api.AwaitingApprovalQuotation;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 変更中の荷主の予約の詳細を承認の画面へ導く照会（D-203。Bolt 121-2）。料金の再見積りと荷主の再承認が残る変更中の予約だけ、見積りの公開 API に問い合わせる。
 */
class AmendmentApprovalLinkQueryServiceTest {

    private static final UUID SHIPPER_USER = UUID.fromString("00000000-0000-0000-0000-000000000301");
    private static final UtcInstant AT = new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"));

    private final List<String> asked = new ArrayList<>();
    private final List<UUID> askedCompanies = new ArrayList<>();
    private final AmendmentApprovalLinkQueryService service =
            new AmendmentApprovalLinkQueryService(new QuotationApprovalTargets((number, company) -> {
                asked.add(number);
                askedCompanies.add(company);
                return Optional.of(new AwaitingApprovalQuotation(2));
            }));

    @Test
    void 料金の対応が残る変更中の予約は承認できる見積りの番号を返す() {
        Booking booking = amending(new AmendmentImpact(true, true));

        assertThat(service.find(booking)).isEqualTo(OptionalInt.of(2));
        assertThat(asked).containsExactly(booking.transportRequestNumber());
        assertThat(askedCompanies).containsExactly(booking.shipperCompanyId().value());
    }

    @Test
    void 承認できる見積りがないときは空にする() {
        AmendmentApprovalLinkQueryService none = new AmendmentApprovalLinkQueryService(
                new QuotationApprovalTargets((number, company) -> Optional.empty()));

        assertThat(none.find(amending(new AmendmentImpact(true, false)))).isEmpty();
    }

    @Test
    void 料金の再見積りが済んで新しい見積りが予約版に入っていれば問い合わせず空にする() {
        Booking amending = amending(new AmendmentImpact(true, false));
        BookingVersion agreed = amending.versions().get(0);
        BookingVersion requoted = BookingVersion.underAmendment(
                2, agreed.terms().withReapprovedQuotation(UUID.randomUUID(), BookingFixture.SHIPPER_APPROVER));
        Booking priceResolved = Booking.reconstitute(
                amending.id(),
                amending.trackingNumber(),
                BookingStatus.AMENDING,
                TransportPhase.BEFORE_PICKUP,
                List.of(agreed, requoted),
                amending.aggregateVersion(),
                amending.amendmentRequests());

        assertThat(service.find(priceResolved)).isEmpty();
        assertThat(asked).isEmpty();
    }

    @Test
    void 料金に影響しない変更中の予約と確定済みの予約は問い合わせず空にする() {
        assertThat(service.find(amending(new AmendmentImpact(false, true)))).isEmpty();
        assertThat(service.find(confirmed())).isEmpty();
        assertThat(asked).isEmpty();
    }

    private static Booking confirmed() {
        return Booking.confirm(
                        new BookingId(UUID.fromString("00000000-0000-0000-0000-0000000e0001")),
                        BookingFixture.allConditions(),
                        BookingFixture.terms(),
                        BookingFixture.TRACKING_NUMBER,
                        BookingFixture.SALES,
                        AT)
                .booking();
    }

    private static Booking amending(AmendmentImpact impact) {
        Booking confirmed = confirmed();
        Booking requested = Booking.reconstitute(
                confirmed.id(),
                confirmed.trackingNumber(),
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                confirmed.versions(),
                1,
                List.of(new AmendmentRequest(
                        1, AmendmentKind.CHANGE, AmendmentStatus.PENDING, "申請", SHIPPER_USER, AT)));
        return ((AmendmentDecisionResult.Decided) requested.approveChange(1, BookingFixture.SALES, AT, "受ける", impact))
                .booking();
    }
}
