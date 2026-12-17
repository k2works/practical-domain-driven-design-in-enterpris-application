package com.example.cargotracker.booking.domain.model.aggregates;

import static com.example.cargotracker.booking.domain.model.BookingFixture.SALES;
import static com.example.cargotracker.booking.domain.model.BookingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.booking.domain.model.BookingFixture.allConditions;
import static com.example.cargotracker.booking.domain.model.BookingFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.entities.BookingVersion;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecision;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentDecisionRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentImpact;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingTerms;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 取消しの申請の承認と、申請の却下（US-05 AC5、B-INV-06。Bolt 65）。 */
class BookingAmendmentDecisionTest {

    private static final BookingId ID = new BookingId(UUID.fromString("00000000-0000-0000-0000-0000000e0001"));
    private static final UtcInstant AT = new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"));
    private static final UtcInstant DECIDED_AT = new UtcInstant(Instant.parse("2026-10-09T02:00:00Z"));
    private static final UUID SHIPPER_USER = UUID.fromString("00000000-0000-0000-0000-000000000301");
    private static final UUID DECIDER = UUID.fromString("00000000-0000-0000-0000-000000000201");

    @Test
    void 取消しの申請を承認すると取消済みになり理由と承認者と時刻が申請に残る() {
        AmendmentDecisionResult result =
                requested(AmendmentKind.CANCELLATION).approveCancellation(1, DECIDER, DECIDED_AT, "  荷主の都合\n");

        assertThat(result).isInstanceOfSatisfying(AmendmentDecisionResult.Decided.class, decided -> {
            assertThat(decided.booking().status()).isEqualTo(BookingStatus.CANCELLED);
            assertThat(decided.booking().transportPhase()).isEqualTo(TransportPhase.BEFORE_PICKUP);
            assertThat(decided.booking().versions()).isEqualTo(confirmed().versions());
            assertThat(decided.booking().amendmentRequests()).containsExactly(decided.request());
            assertThat(decided.request().status()).isEqualTo(AmendmentStatus.APPROVED);
            assertThat(decided.request().decision()).contains(new AmendmentDecision(DECIDER, DECIDED_AT, "荷主の都合"));
        });
    }

    @Test
    void 却下は予約の状態を変えず次の申請を受け付ける() {
        AmendmentDecisionResult result =
                requested(AmendmentKind.CHANGE).rejectAmendment(1, DECIDER, DECIDED_AT, "手配が済んでいる");

        assertThat(result).isInstanceOfSatisfying(AmendmentDecisionResult.Decided.class, decided -> {
            assertThat(decided.booking().status()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(decided.request().status()).isEqualTo(AmendmentStatus.REJECTED);
            assertThat(decided.booking().checkAmendable()).isEmpty();
        });
    }

    @Test
    void 集荷の後でも残った申請は却下できる() {
        Booking pickedUp = ((TransportPhaseChange.Changed)
                        requested(AmendmentKind.CANCELLATION).recordPickup())
                .booking();

        assertThat(pickedUp.rejectAmendment(1, DECIDER, DECIDED_AT, "集荷が済んだ"))
                .isInstanceOfSatisfying(
                        AmendmentDecisionResult.Decided.class,
                        decided -> assertThat(decided.booking().status()).isEqualTo(BookingStatus.IN_TRANSIT));
        assertThat(pickedUp.approveCancellation(1, DECIDER, DECIDED_AT, "取消し"))
                .isEqualTo(refused(AmendmentDecisionRejection.NOT_BEFORE_PICKUP));
    }

    @Test
    void 変更の申請は取消しとして承認できない() {
        assertThat(requested(AmendmentKind.CHANGE).approveCancellation(1, DECIDER, DECIDED_AT, "承認"))
                .isEqualTo(refused(AmendmentDecisionRejection.NOT_CANCELLATION));
    }

    @Test
    void 判断の済んだ申請とない申請は判断できない() {
        Booking rejected = ((AmendmentDecisionResult.Decided)
                        requested(AmendmentKind.CANCELLATION).rejectAmendment(1, DECIDER, DECIDED_AT, "却下"))
                .booking();

        assertThat(rejected.approveCancellation(1, DECIDER, DECIDED_AT, "承認"))
                .isEqualTo(refused(AmendmentDecisionRejection.ALREADY_DECIDED));
        assertThat(rejected.rejectAmendment(1, DECIDER, DECIDED_AT, "却下"))
                .isEqualTo(refused(AmendmentDecisionRejection.ALREADY_DECIDED));
        assertThat(rejected.findAmendmentRequest(2)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "　\n"})
    void 判断の理由が空なら判断できない(String note) {
        assertThat(requested(AmendmentKind.CANCELLATION).approveCancellation(1, DECIDER, DECIDED_AT, note))
                .isEqualTo(refused(AmendmentDecisionRejection.NOTE_REQUIRED));
        assertThat(requested(AmendmentKind.CANCELLATION).rejectAmendment(1, DECIDER, DECIDED_AT, note))
                .isEqualTo(refused(AmendmentDecisionRejection.NOTE_REQUIRED));
    }

    @Test
    void 判断の理由は四千文字まで受け付ける() {
        Booking booking = requested(AmendmentKind.CANCELLATION);

        assertThat(booking.approveCancellation(1, DECIDER, DECIDED_AT, "あ".repeat(4000)))
                .isInstanceOf(AmendmentDecisionResult.Decided.class);
        assertThat(booking.approveCancellation(1, DECIDER, DECIDED_AT, "あ".repeat(4001)))
                .isEqualTo(refused(AmendmentDecisionRejection.NOTE_TOO_LONG));
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true", "true, true"})
    void 料金か経路に影響する変更の承認は版1を残して写しの版2を足し変更中にする(boolean price, boolean route) {
        Booking requested = requested(AmendmentKind.CHANGE);

        AmendmentDecisionResult result =
                requested.approveChange(1, DECIDER, DECIDED_AT, "受ける", new AmendmentImpact(price, route));

        assertThat(result).isInstanceOfSatisfying(AmendmentDecisionResult.Decided.class, decided -> {
            Booking booking = decided.booking();
            assertThat(booking.status()).isEqualTo(BookingStatus.AMENDING);
            assertThat(booking.versions()).hasSize(2);
            assertThat(booking.agreedVersion()).isEqualTo(requested.currentVersion());
            assertThat(booking.currentVersion())
                    .isEqualTo(BookingVersion.underAmendment(
                            2, requested.currentVersion().terms()));
            assertThat(booking.currentVersion().agreed()).isFalse();
            assertThat(decided.request().decision())
                    .contains(new AmendmentDecision(
                            DECIDER, DECIDED_AT, "受ける", Optional.of(new AmendmentImpact(price, route))));
            assertThat(booking.checkAmendable()).contains(AmendmentRejection.UNDER_AMENDMENT);
        });
    }

    @Test
    void 影響のない変更の承認は確定済みのまま版を足さない() {
        Booking requested = requested(AmendmentKind.CHANGE);

        assertThat(requested.approveChange(1, DECIDER, DECIDED_AT, "受ける", new AmendmentImpact(false, false)))
                .isInstanceOfSatisfying(AmendmentDecisionResult.Decided.class, decided -> {
                    assertThat(decided.booking().status()).isEqualTo(BookingStatus.CONFIRMED);
                    assertThat(decided.booking().versions()).isEqualTo(requested.versions());
                    assertThat(decided.request().status()).isEqualTo(AmendmentStatus.APPROVED);
                });
    }

    @Test
    void 取消しの申請は変更として承認できず集荷の後の変更も承認できない() {
        assertThat(requested(AmendmentKind.CANCELLATION)
                        .approveChange(1, DECIDER, DECIDED_AT, "受ける", new AmendmentImpact(true, false)))
                .isEqualTo(refused(AmendmentDecisionRejection.NOT_CHANGE));
        Booking pickedUp =
                ((TransportPhaseChange.Changed) requested(AmendmentKind.CHANGE).recordPickup()).booking();
        assertThat(pickedUp.approveChange(1, DECIDER, DECIDED_AT, "受ける", new AmendmentImpact(true, false)))
                .isEqualTo(refused(AmendmentDecisionRejection.NOT_BEFORE_PICKUP));
    }

    @Test
    void 確定していない版は確定者と時刻の片方だけを持てない() {
        BookingVersion confirmed = confirmed().currentVersion();

        BookingTerms terms = confirmed.terms();
        UUID confirmedBy = confirmed.confirmedBy();
        UtcInstant committedAt = confirmed.committedAt();

        assertThatThrownBy(() -> new BookingVersion(2, terms, confirmedBy, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BookingVersion(2, terms, null, committedAt))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static AmendmentDecisionResult refused(AmendmentDecisionRejection rejection) {
        return new AmendmentDecisionResult.Refused(rejection);
    }

    private static Booking confirmed() {
        return Booking.confirm(ID, allConditions(), terms(), TRACKING_NUMBER, SALES, AT)
                .booking();
    }

    private static Booking requested(AmendmentKind kind) {
        Booking booking = confirmed();
        return Booking.reconstitute(
                ID,
                TRACKING_NUMBER,
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                booking.versions(),
                1,
                List.of(new AmendmentRequest(1, kind, AmendmentStatus.PENDING, "申請", SHIPPER_USER, AT)));
    }
}
