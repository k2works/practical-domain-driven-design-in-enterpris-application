package com.example.cargotracker.booking.domain.model.aggregates;

import static com.example.cargotracker.booking.domain.model.BookingFixture.SALES;
import static com.example.cargotracker.booking.domain.model.BookingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.booking.domain.model.BookingFixture.allConditions;
import static com.example.cargotracker.booking.domain.model.BookingFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentHandover;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentRejection;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TransportPhase;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 本予約の後の変更・取消しの申請（US-05 AC3、B-INV-06・13。Bolt 64）。 */
class BookingAmendmentTest {

    private static final BookingId ID = new BookingId(UUID.fromString("00000000-0000-0000-0000-0000000e0001"));
    private static final UtcInstant COMMITTED_AT = new UtcInstant(Instant.parse("2026-10-08T08:59:00Z"));
    private static final UtcInstant REQUESTED_AT = new UtcInstant(Instant.parse("2026-10-09T01:00:00Z"));
    private static final UUID SHIPPER_USER = UUID.fromString("00000000-0000-0000-0000-000000000301");

    @ParameterizedTest
    @EnumSource(AmendmentKind.class)
    void 集荷の前の申請は予約の状態を変えず承認待ちとして記録する(AmendmentKind kind) {
        AmendmentRequestResult result =
                confirmed().requestAmendment(kind, "  出荷の予定が変わった\n", SHIPPER_USER, REQUESTED_AT);

        assertThat(result).isInstanceOfSatisfying(AmendmentRequestResult.Accepted.class, accepted -> {
            AmendmentRequest expected =
                    new AmendmentRequest(1, kind, AmendmentStatus.PENDING, "出荷の予定が変わった", SHIPPER_USER, REQUESTED_AT);
            assertThat(accepted.request()).isEqualTo(expected);
            assertThat(accepted.booking().amendmentRequests()).containsExactly(expected);
            assertThat(accepted.booking().status()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(accepted.booking().transportPhase()).isEqualTo(TransportPhase.BEFORE_PICKUP);
            assertThat(accepted.booking().versions()).isEqualTo(confirmed().versions());
            // 集約の版は、リポジトリが保存のときに増やす
            assertThat(accepted.booking().aggregateVersion()).isZero();
        });
    }

    @Test
    void 承認待ちの申請があれば次の申請を受け付けない() {
        Booking pending = accepted(confirmed());

        assertThat(pending.requestAmendment(AmendmentKind.CANCELLATION, "出荷を取りやめた", SHIPPER_USER, REQUESTED_AT))
                .isEqualTo(new AmendmentRequestResult.Refused(AmendmentRejection.ALREADY_PENDING));
        assertThat(pending.checkAmendable()).contains(AmendmentRejection.ALREADY_PENDING);
    }

    @ParameterizedTest
    @EnumSource(
            value = AmendmentStatus.class,
            names = {"APPROVED", "REJECTED"})
    void 判断が済んだ申請の次は次の申請番号で受け付ける(AmendmentStatus decided) {
        Booking booking = withRequests(
                BookingStatus.CONFIRMED,
                TransportPhase.BEFORE_PICKUP,
                List.of(new AmendmentRequest(1, AmendmentKind.CHANGE, decided, "前の申請", SHIPPER_USER, REQUESTED_AT)));

        assertThat(booking.requestAmendment(AmendmentKind.CANCELLATION, "出荷を取りやめた", SHIPPER_USER, REQUESTED_AT))
                .isInstanceOfSatisfying(
                        AmendmentRequestResult.Accepted.class,
                        accepted -> assertThat(accepted.request().requestNo()).isEqualTo(2));
    }

    @Test
    void 確定済みで輸送段階が集荷の後の食い違う予約は申請を受け付けない() {
        Booking booking = withRequests(BookingStatus.CONFIRMED, TransportPhase.AFTER_PICKUP, List.of());

        assertThat(booking.requestAmendment(AmendmentKind.CHANGE, "出荷の予定が変わった", SHIPPER_USER, REQUESTED_AT))
                .isEqualTo(new AmendmentRequestResult.Refused(AmendmentRejection.NOT_BEFORE_PICKUP));
    }

    @ParameterizedTest
    @CsvSource({"IN_TRANSIT, AFTER_PICKUP", "COMPLETED, COMPLETED"})
    void 集荷の後の予約の申請は引き継ぐために記録し承認待ちがあっても次を受け付ける(BookingStatus status, TransportPhase phase) {
        Booking booking = withRequests(status, phase, List.of());

        assertThat(booking.afterPickup()).isTrue();
        // 入口の判定（承認を待てる申請ができるか）は、今も「集荷の前でない」
        assertThat(booking.checkAmendable()).contains(AmendmentRejection.NOT_BEFORE_PICKUP);
        Booking first = accepted(booking);
        assertThat(first.requestAmendment(AmendmentKind.CANCELLATION, "出荷を取りやめた", SHIPPER_USER, REQUESTED_AT))
                .isInstanceOfSatisfying(
                        AmendmentRequestResult.Accepted.class,
                        accepted -> assertThat(accepted.request().requestNo()).isEqualTo(2));
    }

    @ParameterizedTest
    @CsvSource({"2, true", "3, false", "4, true"})
    void 期待版が今の版と違えば更新されていると判定する(long expectedVersion, boolean updated) {
        Booking booking = withRequests(BookingStatus.CONFIRMED, TransportPhase.BEFORE_PICKUP, List.of());

        assertThat(booking.differsFrom(expectedVersion)).isEqualTo(updated);
    }

    @Test
    void 集荷の前の予約は集荷の後ではない() {
        assertThat(confirmed().afterPickup()).isFalse();
    }

    @Test
    void 承認待ちの申請を引き継ぐと引き継ぎの記録が残り予約の状態と版は変わらない() {
        Booking pending = accepted(confirmed());
        AmendmentHandover handover = new AmendmentHandover(REQUESTED_AT, "SC-2026-0001");

        AmendmentHandoverResult result = pending.handOver(1, handover);

        assertThat(result.request().status()).isEqualTo(AmendmentStatus.ESCALATED);
        assertThat(result.request().handover()).contains(handover);
        assertThat(result.request().decision()).isEmpty();
        assertThat(result.booking().amendmentRequests()).containsExactly(result.request());
        assertThat(result.booking().status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(result.booking().versions()).isEqualTo(pending.versions());
        assertThat(result.booking().aggregateVersion()).isEqualTo(pending.aggregateVersion());
        assertThat(result.booking().pendingRequest()).isEmpty();
        assertThat(pending.pendingRequest())
                .contains(pending.amendmentRequests().getFirst());
    }

    @Test
    void 承認待ちでない申請は引き継げない() {
        AmendmentHandover handover = new AmendmentHandover(REQUESTED_AT, "SC-2026-0001");
        Booking handedOver = accepted(confirmed()).handOver(1, handover).booking();

        assertThatIllegalStateException().isThrownBy(() -> handedOver.handOver(1, handover));
    }

    @Test
    void 変更中の予約は変更中を理由に申請を受け付けない() {
        assertThat(withRequests(BookingStatus.AMENDING, TransportPhase.BEFORE_PICKUP, List.of())
                        .checkAmendable())
                .contains(AmendmentRejection.UNDER_AMENDMENT);
    }

    @Test
    void 取り消した予約は取消済みを理由に申請を受け付けない() {
        assertThat(withRequests(BookingStatus.CANCELLED, TransportPhase.BEFORE_PICKUP, List.of())
                        .checkAmendable())
                .contains(AmendmentRejection.CANCELLED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\n　"})
    void 内容と理由が空なら受け付けない(String detail) {
        assertThat(confirmed().requestAmendment(AmendmentKind.CHANGE, detail, SHIPPER_USER, REQUESTED_AT))
                .isEqualTo(new AmendmentRequestResult.Refused(AmendmentRejection.DETAIL_REQUIRED));
    }

    @Test
    void 内容と理由は四千文字まで受け付ける() {
        assertThat(confirmed().requestAmendment(AmendmentKind.CHANGE, "あ".repeat(4000), SHIPPER_USER, REQUESTED_AT))
                .isInstanceOf(AmendmentRequestResult.Accepted.class);
        assertThat(confirmed().requestAmendment(AmendmentKind.CHANGE, "あ".repeat(4001), SHIPPER_USER, REQUESTED_AT))
                .isEqualTo(new AmendmentRequestResult.Refused(AmendmentRejection.DETAIL_TOO_LONG));
    }

    @Test
    void 承認待ちの申請は集荷と引渡しの記録を妨げず残る() {
        Booking pending = accepted(confirmed());

        assertThat(pending.recordDelivery()).isInstanceOfSatisfying(TransportPhaseChange.Changed.class, changed -> {
            assertThat(changed.booking().status()).isEqualTo(BookingStatus.COMPLETED);
            assertThat(changed.booking().amendmentRequests()).isEqualTo(pending.amendmentRequests());
        });
        assertThat(pending.recordPickup()).isInstanceOfSatisfying(TransportPhaseChange.Changed.class, changed -> {
            assertThat(changed.booking().status()).isEqualTo(BookingStatus.IN_TRANSIT);
            assertThat(changed.booking().amendmentRequests()).isEqualTo(pending.amendmentRequests());
        });
    }

    private static Booking confirmed() {
        return Booking.confirm(ID, allConditions(), terms(), TRACKING_NUMBER, SALES, COMMITTED_AT)
                .booking();
    }

    private static Booking accepted(Booking booking) {
        return ((AmendmentRequestResult.Accepted)
                        booking.requestAmendment(AmendmentKind.CHANGE, "出荷の予定が変わった", SHIPPER_USER, REQUESTED_AT))
                .booking();
    }

    private static Booking withRequests(BookingStatus status, TransportPhase phase, List<AmendmentRequest> requests) {
        return Booking.reconstitute(
                ID, TRACKING_NUMBER, status, phase, confirmed().versions(), 3, requests);
    }
}
