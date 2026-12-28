package com.example.cargotracker.booking.acceptance;

import static com.example.cargotracker.booking.domain.model.BookingFixture.SALES;
import static com.example.cargotracker.booking.domain.model.BookingFixture.SHIPPER_COMPANY;
import static com.example.cargotracker.booking.domain.model.BookingFixture.allConditions;
import static com.example.cargotracker.booking.domain.model.BookingFixture.processedCommand;
import static com.example.cargotracker.booking.domain.model.BookingFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.domain.model.aggregates.AmendmentDecisionResult;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequestResult;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingSummary;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingTerms;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 受入テストのメモリのリポジトリの並びが、MyBatis の実装（BookingMapper.xml の findRecentSummaries）と同じであること（Bolt 124。F-8）。 */
class InMemoryBookingRepositoryTest {

    private static final UUID OPERATOR = UUID.fromString("00000000-0000-0000-0000-000000000201");
    private static final UtcInstant OLD = new UtcInstant(Instant.parse("2026-10-01T00:00:00Z"));
    private static final UtcInstant NEW = new UtcInstant(Instant.parse("2026-10-05T00:00:00Z"));
    private static final UtcInstant DECIDED = new UtcInstant(Instant.parse("2026-10-06T00:00:00Z"));

    private final InMemoryBookingRepository repository = new InMemoryBookingRepository();

    @Test
    void 変更中の予約は確定が古くても先に出し_実際の状態を要約に載せる() {
        Booking confirmedOlder = booked(1, OLD);
        Booking amending = amending(confirmedOlder);
        Booking confirmedNewer = booked(2, NEW);
        repository.save(amending, OPERATOR, processedCommand(confirmedOlder));
        repository.save(confirmedNewer, OPERATOR, processedCommand(confirmedNewer));

        assertThat(repository.findRecentSummaries(Set.of(new CompanyId(SHIPPER_COMPANY)), 10))
                .extracting(BookingSummary::trackingNumber, BookingSummary::status)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(amending.trackingNumber(), BookingStatus.AMENDING),
                        org.assertj.core.groups.Tuple.tuple(confirmedNewer.trackingNumber(), BookingStatus.CONFIRMED));
    }

    private static Booking booked(int no, UtcInstant at) {
        return Booking.confirm(
                        new BookingId(UUID.fromString("00000000-0000-0000-0000-0000000e00" + (10 + no))),
                        allConditions(),
                        termsOf(no),
                        new TrackingNumber("CTABCDEFGH23" + (44 + no)),
                        SALES,
                        at)
                .booking();
    }

    /** 見積りと見積依頼が別の予約の条件（同じ見積りの予約は 2 件できない）。 */
    private static BookingTerms termsOf(int no) {
        BookingTerms base = terms();
        return new BookingTerms(
                UUID.randomUUID(),
                base.transportRequestVersionNo(),
                "TR-2026-000" + no,
                UUID.randomUUID(),
                base.quotationNo(),
                base.shipperCompanyId(),
                base.consigneeCompanyId(),
                base.routingCaseNumber(),
                base.routeVersionNo(),
                base.cargoCategory(),
                base.cargoSummary(),
                base.shipperApproverId());
    }

    private static Booking amending(Booking confirmed) {
        Booking requested = ((AmendmentRequestResult.Accepted)
                        confirmed.requestAmendment(AmendmentKind.CHANGE, "申請", SALES, OLD))
                .booking();
        return ((AmendmentDecisionResult.Decided)
                        requested.approveChange(1, SALES, DECIDED, "受ける", new AmendmentImpact(true, false)))
                .booking();
    }
}
