package com.example.cargotracker.booking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.application.internal.commands.CancelAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.ConfirmAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commands.RequoteAmendmentCommand;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCancellationCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCancellationOutcome;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentConfirmationOutcome;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentPricingCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.AmendmentRequoteOutcome;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentConfirmationRefusal;
import com.example.cargotracker.booking.domain.model.aggregates.AmendmentRequoteRefusal;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 料金に影響する変更で変更中になった予約の、再見積りと荷主の再承認と確定のステップ（US-05 AC4、B-INV-08。Bolt 100-2）。営業担当者は、
 * 予約の荷主企業を担当する。見積りへの操作は予約の入力ポートだけを呼ぶ（見積りの公開 API を通る）。
 */
public class AmendmentRequoteSteps {

    private final AmendmentPricingCommandService pricingService;
    private final AmendmentCommandService amendmentService;
    private final AmendmentCancellationCommandService cancellationService;
    private final InMemoryBookingRepository bookings;
    private UUID originalQuotationId;
    private UUID agreedQuotationBeforeCancellation;
    private AmendmentRequoteOutcome requoteOutcome;
    private AmendmentConfirmationOutcome confirmationOutcome;
    private AmendmentCancellationOutcome cancellationOutcome;

    public AmendmentRequoteSteps(
            AmendmentPricingCommandService pricingService,
            AmendmentCommandService amendmentService,
            AmendmentCancellationCommandService cancellationService,
            InMemoryBookingRepository bookings) {
        this.pricingService = pricingService;
        this.amendmentService = amendmentService;
        this.cancellationService = cancellationService;
        this.bookings = bookings;
    }

    @もし("営業担当者が予約の変更を新しい料金で再見積りする")
    public void 再見積りする() {
        再見積りする("2026-12-31T00:00:00Z");
    }

    @もし("営業担当者が有効期限 {string} で予約の変更を新しい料金で再見積りする")
    public void 有効期限を指定して再見積りする(String expiresAt) {
        再見積りする(expiresAt);
    }

    private void 再見積りする(String expiresAt) {
        Booking booking = bookings.findAll().getFirst();
        originalQuotationId = booking.agreedQuotationId();
        requoteOutcome = pricingService.requote(new RequoteAmendmentCommand(
                booking.trackingNumber().value(),
                booking.aggregateVersion(),
                List.of(new RequoteAmendmentCommand.Line("海上運賃（変更後）", new BigDecimal("1800.00"), null)),
                "USD",
                new UtcInstant(Instant.parse(expiresAt)),
                sales(booking)));
    }

    @もし("営業担当者が予約の変更を取りやめる")
    public void 取りやめる() {
        Booking booking = bookings.findAll().getFirst();
        agreedQuotationBeforeCancellation = booking.agreedQuotationId();
        cancellationOutcome = cancellationService.cancel(new CancelAmendmentCommand(
                booking.trackingNumber().value(), booking.aggregateVersion(), sales(booking)));
        assertThat(cancellationOutcome).isEqualTo(new AmendmentCancellationOutcome.Cancelled());
    }

    @ならば("予約は変更前の合意のまま確定済みに戻り、現在の合意の見積りは取りやめる前と同じである")
    public void 変更前の合意のまま確定済みに戻る() {
        Booking booking = bookings.findAll().getFirst();
        assertThat(booking.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.currentVersion().agreed()).isTrue();
        assertThat(booking.agreedQuotationId()).isEqualTo(agreedQuotationBeforeCancellation);
        assertThat(booking.currentVersion().terms())
                .isEqualTo(booking.versions().getFirst().terms());
    }

    @ならば("見積り {int} を提示して荷主の再承認を待つ")
    public void 提示して再承認を待つ(int quotationNo) {
        assertThat(requoteOutcome).isEqualTo(new AmendmentRequoteOutcome.Requoted(quotationNo));
    }

    @ならば("再見積りは予約が {string} ため断られる")
    public void 予約が再見積りを断る(String reason) {
        assertThat(requoteOutcome)
                .isEqualTo(new AmendmentRequoteOutcome.Refused(AmendmentRequoteRefusal.valueOf(refusalName(reason))));
    }

    @もし("営業担当者が予約の変更の確定を試みる")
    public void 確定を試みる() {
        Booking booking = bookings.findAll().getFirst();
        confirmationOutcome = amendmentService.confirmAmendment(new ConfirmAmendmentCommand(
                booking.trackingNumber().value(), booking.aggregateVersion(), sales(booking)));
    }

    @ならば("確定は {string} ため断られ、予約は変更中のままである")
    public void 確定を断られる(String reason) {
        assertThat(confirmationOutcome)
                .isEqualTo(new AmendmentConfirmationOutcome.Rejected(
                        AmendmentConfirmationRefusal.valueOf(confirmationName(reason))));
        assertThat(bookings.findAll().getFirst().status()).isEqualTo(BookingStatus.AMENDING);
    }

    @ならば("予約は確定済みに戻り、現在の合意の見積りは再見積りした見積りで、経路版は {int} である")
    public void 確定済みに戻り再見積りした見積りが合意になる(int routeVersionNo) {
        Booking booking = bookings.findAll().getFirst();
        assertThat(booking.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.agreedVersion().terms().routeVersionNo()).isEqualTo(routeVersionNo);
        assertThat(booking.agreedQuotationId()).isNotEqualTo(originalQuotationId);
        assertThat(booking.agreedVersion().terms().shipperApproverId()).isNotNull();
    }

    private static AuthenticatedActor sales(Booking booking) {
        CompanyId shipper = booking.currentVersion().terms().shipperCompanyId();
        return new AuthenticatedActor(
                new UserId(UUID.fromString("00000000-0000-0000-0000-000000000201")),
                shipper,
                Set.of(Role.SALES),
                "担当者",
                "荷主",
                Set.of(shipper));
    }

    private static String refusalName(String reason) {
        return switch (reason) {
            case "変更中でない" -> "NOT_UNDER_AMENDMENT";
            case "料金の再見積りが要らない" -> "NO_PRICE_REQUOTE_NEEDED";
            case "経路の再設計の確定が先の" -> "ROUTE_NOT_RESOLVED";
            default -> throw new IllegalArgumentException("未定義の理由: " + reason);
        };
    }

    private static String confirmationName(String reason) {
        return switch (reason) {
            case "料金の再見積りと荷主の再承認が済んでいない" -> "PRICE_NOT_RESOLVED";
            case "経路の再設計の確定が届いていない" -> "ROUTE_NOT_RESOLVED";
            default -> throw new IllegalArgumentException("未定義の理由: " + reason);
        };
    }
}
