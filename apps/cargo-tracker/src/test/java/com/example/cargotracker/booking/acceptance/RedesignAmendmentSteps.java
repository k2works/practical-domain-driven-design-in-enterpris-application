package com.example.cargotracker.booking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.application.internal.commands.ConfirmAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.DecideAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequestAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentConfirmationOutcome;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentDecisionOutcome;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequestOutcome;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import java.util.Set;
import java.util.UUID;

/**
 * 再設計の流れの予約（見積りから確定した本予約）を、再設計の前に変更中にするステップ（W13 の H-3。Bolt 88）。追跡番号は経路の流れで
 * 発行された値なので、予約の入れ物から読む。荷主・営業は、その予約の荷主企業に属する担当者にする。
 */
public class RedesignAmendmentSteps {

    private final AmendmentCommandService commandService;
    private final InMemoryBookingRepository bookings;

    public RedesignAmendmentSteps(AmendmentCommandService commandService, InMemoryBookingRepository bookings) {
        this.commandService = commandService;
        this.bookings = bookings;
    }

    @もし("荷主担当者が予約の変更を申請し、営業担当者が経路に影響ありとして承認して予約が変更中になる")
    public void 予約を変更中にする() {
        変更中にする(false, true);
    }

    /** 経路に影響しない変更中の予約は、再設計で確定した新しい経路版を受けない（Bolt 99-1 の後も追従を拒否される例）。 */
    @もし("荷主担当者が予約の変更を申請し、営業担当者が料金だけに影響ありとして承認して予約が変更中になる")
    public void 予約を料金だけで変更中にする() {
        変更中にする(true, false);
    }

    /** 料金と経路の両方に影響する変更は、経路の再設計の確定と料金の再承認の両方がそろうまで確定できない（Bolt 100-2）。 */
    @もし("荷主担当者が予約の変更を申請し、営業担当者が料金と経路の両方に影響ありとして承認して予約が変更中になる")
    public void 予約を料金と経路で変更中にする() {
        変更中にする(true, true);
    }

    private void 変更中にする(boolean priceAffected, boolean routeAffected) {
        Booking booking = bookings.findAll().getFirst();
        CompanyId shipper = booking.currentVersion().terms().shipperCompanyId();
        String trackingNumber = booking.trackingNumber().value();
        AuthenticatedActor shipperActor =
                actor("00000000-0000-0000-0000-000000000301", Role.SHIPPER, shipper, Set.of());
        AuthenticatedActor salesActor =
                actor("00000000-0000-0000-0000-000000000201", Role.SALES, shipper, Set.of(shipper));

        AmendmentRequestOutcome requested = commandService.request(new RequestAmendmentCommand(
                trackingNumber, booking.aggregateVersion(), AmendmentKind.CHANGE, "揚地を変えたい", shipperActor));
        assertThat(requested).isEqualTo(new AmendmentRequestOutcome.Requested(1));
        Booking requestedBooking =
                bookings.findByTrackingNumber(booking.trackingNumber()).orElseThrow();
        AmendmentDecisionOutcome decided = commandService.decide(new DecideAmendmentCommand(
                trackingNumber,
                1,
                requestedBooking.aggregateVersion(),
                true,
                priceAffected,
                routeAffected,
                "揚地の変更を受ける",
                salesActor));
        assertThat(decided).isInstanceOf(AmendmentDecisionOutcome.Decided.class);
    }

    /** 変更中の予約を、営業担当者が確定済みに戻す（Bolt 99-1）。 */
    @もし("営業担当者が予約の変更を確定する")
    public void 変更を確定する() {
        Booking booking = bookings.findAll().getFirst();
        CompanyId shipper = booking.currentVersion().terms().shipperCompanyId();
        AuthenticatedActor salesActor =
                actor("00000000-0000-0000-0000-000000000201", Role.SALES, shipper, Set.of(shipper));

        AmendmentConfirmationOutcome outcome = commandService.confirmAmendment(
                new ConfirmAmendmentCommand(booking.trackingNumber().value(), booking.aggregateVersion(), salesActor));

        assertThat(outcome).isEqualTo(new AmendmentConfirmationOutcome.Confirmed());
    }

    @ならば("予約は確定済みに戻り、現在の合意の経路版は {int} である")
    public void 予約が確定済みに戻る(int routeVersionNo) {
        Booking booking = bookings.findAll().getFirst();
        assertThat(booking.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.agreedVersion().terms().routeVersionNo()).isEqualTo(routeVersionNo);
    }

    @ならば("予約は変更中のまま、現在の合意の経路版は {int} である")
    public void 予約が変更中のまま(int routeVersionNo) {
        Booking booking = bookings.findAll().getFirst();
        assertThat(booking.status()).isEqualTo(BookingStatus.AMENDING);
        assertThat(booking.agreedVersion().terms().routeVersionNo()).isEqualTo(routeVersionNo);
    }

    private static AuthenticatedActor actor(String userId, Role role, CompanyId company, Set<CompanyId> assigned) {
        return new AuthenticatedActor(
                new UserId(UUID.fromString(userId)), company, Set.of(role), "担当者", "荷主", assigned);
    }
}
