package com.example.cargotracker.routing.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.interfaces.api.BookingAmendmentRequestNote;
import com.example.cargotracker.routing.application.internal.outboundservices.acl.BookingAmendmentRequests;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseFixture;
import com.example.cargotracker.routing.domain.model.valueobjects.AmendmentRequestNote;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignReasonCode;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignRecord;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteApprover;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 再設計の画面に出す、荷主の申請の内容と理由（D-200。Bolt 122）。予約の変更による再設計の案件だけ、予約に問い合わせる。 */
class RoutingAmendmentNoticeQueryServiceTest {

    private static final UtcInstant AT = new UtcInstant(Instant.parse("2026-10-08T06:00:00Z"));
    private static final BookingAmendmentRequestNote NOTE = new BookingAmendmentRequestNote(2, "揚地を変えたい", AT);

    private final List<String> asked = new ArrayList<>();
    private final RoutingAmendmentNoticeQueryService service =
            new RoutingAmendmentNoticeQueryService(new BookingAmendmentRequests((transportRequestId, caseNumber) -> {
                asked.add(caseNumber);
                return Optional.of(NOTE);
            }));

    @Test
    void 予約の変更による再設計要の案件は申請の内容と理由を返す() {
        RoutingCase routingCase = RoutingCaseFixture.redesignRequired(
                new RedesignRecord(AT, List.of(RedesignReasonCode.AMENDMENT_REQUESTED)));

        assertThat(service.find(routingCase)).contains(new AmendmentRequestNote(2, "揚地を変えたい", AT));
        assertThat(asked).containsExactly(routingCase.number().text());
    }

    @Test
    void 予約の変更によらない再設計要の案件と確定した案件は予約に問い合わせず空にする() {
        RoutingCase other = RoutingCaseFixture.redesignRequired(
                new RedesignRecord(AT, List.of(RedesignReasonCode.DEADLINE_EXCEEDED)));
        RoutingCase confirmed = RoutingCaseFixture.confirmed().routingCase();

        assertThat(service.find(other)).isEmpty();
        assertThat(service.find(confirmed)).isEmpty();
        assertThat(asked).isEmpty();
    }

    @Test
    void 再設計を始めた後の版も_予約の変更によるときだけ申請を返す() {
        RoutingCase byAmendment = RoutingCaseFixture.redesignRequired(
                new RedesignRecord(AT, List.of(RedesignReasonCode.AMENDMENT_REQUESTED)));
        byAmendment.startRedesign(new RouteApprover(UUID.randomUUID(), true));
        RoutingCase byDeadline = RoutingCaseFixture.redesignRequired(
                new RedesignRecord(AT, List.of(RedesignReasonCode.DEADLINE_EXCEEDED)));
        byDeadline.startRedesign(new RouteApprover(UUID.randomUUID(), true));

        assertThat(service.find(byAmendment)).contains(new AmendmentRequestNote(2, "揚地を変えたい", AT));
        assertThat(service.find(byDeadline)).isEmpty();
        assertThat(asked).containsExactly(byAmendment.number().text());
    }
}
