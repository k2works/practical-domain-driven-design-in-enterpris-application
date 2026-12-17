package com.example.cargotracker.quotation.domain.model.aggregates;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTerms;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.Withdrawal;
import com.example.cargotracker.quotation.domain.model.valueobjects.WithdrawalRejection;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 本予約前の取下げ（US-05 AC2。Bolt 63。CP-63-1・CP-63-2）。承認を要さず、理由を伴って取下げ済み（値は WITHDRAWN）にする。
 */
class TransportRequestWithdrawalTest {

    private static final UserId SHIPPER_USER = new UserId(UUID.randomUUID());
    private static final UtcInstant SUBMITTED_AT = new UtcInstant(Instant.parse("2026-10-05T01:00:00Z"));
    private static final UtcInstant WITHDRAWN_AT = new UtcInstant(Instant.parse("2026-10-07T01:00:00Z"));
    private static final ShipmentTerms TERMS = ShipmentTermsFixture.generalCargo();

    private final TransportRequestId id = new TransportRequestId(UUID.randomUUID());
    private final CompanyId shipper = new CompanyId(UUID.randomUUID());

    @ParameterizedTest
    @EnumSource(
            value = TransportRequestStatus.class,
            names = {"DRAFT", "UNDER_REVIEW", "QUOTING", "QUOTED", "ROUTING", "AWAITING_APPROVAL", "READY_TO_BOOK"})
    void 本予約の前は理由を伴って取下げ済みになり版は変わらない(TransportRequestStatus status) {
        TransportRequest request = in(status);

        assertThat(request.withdraw(1, SHIPPER_USER, "  出荷を取りやめた ", WITHDRAWN_AT))
                .isEmpty();

        assertThat(request.status()).isEqualTo(TransportRequestStatus.WITHDRAWN);
        assertThat(request.withdrawal()).hasValue(new Withdrawal("出荷を取りやめた", SHIPPER_USER, WITHDRAWN_AT));
        assertThat(request.currentVersion().versionNo()).isEqualTo(1);
        assertThat(request.newVersion()).isEmpty();
        assertThat(request.domainEvents()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(
            value = TransportRequestStatus.class,
            names = {"WITHDRAWN", "BOOKED"})
    void 予約確定済みと終わった状態は取り下げられない(TransportRequestStatus status) {
        TransportRequest request = in(status);

        assertThat(request.withdraw(1, SHIPPER_USER, "理由", WITHDRAWN_AT))
                .hasValue(WithdrawalRejection.NOT_WITHDRAWABLE);

        assertThat(request.status()).isEqualTo(status);
        assertThat(request.withdrawal()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void 理由がなければ取り下げない(String reason) {
        TransportRequest request = in(TransportRequestStatus.QUOTED);

        assertThat(request.withdraw(1, SHIPPER_USER, reason, WITHDRAWN_AT))
                .hasValue(WithdrawalRejection.REASON_REQUIRED);

        assertThat(request.status()).isEqualTo(TransportRequestStatus.QUOTED);
    }

    @Test
    void 理由は4000文字まで() {
        assertThat(in(TransportRequestStatus.QUOTED).withdraw(1, SHIPPER_USER, "あ".repeat(4000), WITHDRAWN_AT))
                .isEmpty();
        assertThat(in(TransportRequestStatus.QUOTED).withdraw(1, SHIPPER_USER, "あ".repeat(4001), WITHDRAWN_AT))
                .hasValue(WithdrawalRejection.REASON_TOO_LONG);
    }

    @Test
    void 見ていた版が現在の版でなければ取り下げない() {
        assertThat(in(TransportRequestStatus.QUOTED).withdraw(2, SHIPPER_USER, "理由", WITHDRAWN_AT))
                .hasValue(WithdrawalRejection.STALE_VERSION);
    }

    private TransportRequest in(TransportRequestStatus status) {
        TransportRequest submitted = TransportRequest.submit(
                id, new TransportRequestNumber(2026, 1), shipper, TERMS, SHIPPER_USER, SUBMITTED_AT);
        return TransportRequest.reconstitute(
                id, submitted.number(), shipper, status, submitted.currentVersion(), List.of(), 0L);
    }
}
