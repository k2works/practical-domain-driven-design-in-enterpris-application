package com.example.cargotracker.booking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentKind;
import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.UtcInstant;
import io.cucumber.java.ja.かつ;
import java.time.Instant;

/**
 * 集荷の後の変更・取消しの有人対応への引き継ぎ（US-05 AC6、B-INV-07。Bolt 66）の、申請の側のステップ定義。起票した有人案件は追跡の
 * ステップ定義（AmendmentCaseSteps）が確かめる。
 */
public class AmendmentHandoverSteps {

    private static final TrackingNumber TRACKING = new TrackingNumber("CTABCDEFGH2345");

    private final InMemoryBookingRepository bookings;

    public AmendmentHandoverSteps(InMemoryBookingRepository bookings) {
        this.bookings = bookings;
    }

    @かつ("申請 {int} は {string} で有人対応へ引き継がれ、内容と理由 {string} と受付番号と引き継ぎ日時 {string} が記録されている")
    public void 引き継ぎが記録されている(int requestNo, String kind, String detail, String handedOverAt) {
        AmendmentRequest request = request(requestNo);
        assertThat(request.kind()).isEqualTo("変更".equals(kind) ? AmendmentKind.CHANGE : AmendmentKind.CANCELLATION);
        assertThat(request.status()).isEqualTo(AmendmentStatus.ESCALATED);
        assertThat(request.detail()).isEqualTo(detail);
        assertThat(request.decision()).isEmpty();
        assertThat(request.handover()).hasValueSatisfying(handover -> {
            assertThat(handover.handedOverAt()).isEqualTo(new UtcInstant(Instant.parse(handedOverAt)));
            assertThat(handover.caseNumber()).matches("SC-\\d{4}-\\d{4,}");
        });
    }

    private AmendmentRequest request(int requestNo) {
        Booking booking = bookings.findByTrackingNumber(TRACKING).orElseThrow();
        return booking.amendmentRequests().get(requestNo - 1);
    }
}
