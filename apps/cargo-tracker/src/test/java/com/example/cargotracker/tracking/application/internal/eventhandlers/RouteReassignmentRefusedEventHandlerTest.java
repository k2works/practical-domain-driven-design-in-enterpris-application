package com.example.cargotracker.tracking.application.internal.eventhandlers;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.BOOKING_ID;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.CONSIGNEE;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.SHIPPER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.STARTED_AT;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.TRACKING_NUMBER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.schedule;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.routing.domain.events.RouteReassignmentRefused;
import com.example.cargotracker.tracking.acceptance.InMemoryTrackingRecordRepository;
import com.example.cargotracker.tracking.application.internal.commandservices.RouteReassignmentRefusalCases;
import com.example.cargotracker.tracking.application.internal.commandservices.SystemServiceCaseOpener;
import com.example.cargotracker.tracking.domain.model.aggregates.CountingServiceCaseNumberIssuer;
import com.example.cargotracker.tracking.domain.model.aggregates.InMemoryServiceCaseRepository;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.valueobjects.BusinessCalendar;
import com.example.cargotracker.tracking.domain.model.valueobjects.BusinessDay;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServiceCaseKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.ServicePriority;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * DE-36 再設計の追従を拒否された（見積り・予約）を受けて有人案件を起票する（W13 の H-3。Bolt 88）。追跡があれば再設計の案件（追跡番号つき）、
 * なければ見積り相談の案件（荷主だけで起票できる。CP-88 の決定）。どちらも優先度は高。再配信で重複しない。
 */
class RouteReassignmentRefusedEventHandlerTest {

    private final InMemoryServiceCaseRepository serviceCases = new InMemoryServiceCaseRepository();
    private final InMemoryTrackingRecordRepository trackingRecords = new InMemoryTrackingRecordRepository();
    private final RouteReassignmentRefusedEventHandler handler = new RouteReassignmentRefusedEventHandler(
            new RouteReassignmentRefusalCases(new SystemServiceCaseOpener(
                    serviceCases,
                    new CountingServiceCaseNumberIssuer(),
                    (from, to) -> calendar(),
                    Clock.fixed(Instant.parse("2026-11-02T01:00:00Z"), ZoneOffset.UTC))),
            trackingRecords);

    private static BusinessCalendar calendar() {
        ZoneId jst = ZoneId.of("Asia/Tokyo");
        List<BusinessDay> days = new ArrayList<>();
        for (LocalDate date = LocalDate.of(2026, 11, 1);
                !date.isAfter(LocalDate.of(2027, 1, 31));
                date = date.plusDays(1)) {
            boolean weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY;
            days.add(
                    weekend
                            ? BusinessDay.closed(date, jst, null)
                            : BusinessDay.open(date, LocalTime.of(9, 0), LocalTime.of(18, 0), jst, null));
        }
        return BusinessCalendar.of(days);
    }

    private static RouteReassignmentRefused event(String target, String reason) {
        return new RouteReassignmentRefused(
                UUID.fromString("00000000-0000-0000-0000-0000000088a1"),
                "RC-2026-0001",
                2,
                1,
                target,
                reason,
                UUID.randomUUID(),
                SHIPPER,
                UUID.randomUUID());
    }

    private void saveTracking() {
        trackingRecords.save(
                TrackingRecord.start(TRACKING_NUMBER, BOOKING_ID, SHIPPER, CONSIGNEE, schedule(), STARTED_AT)
                        .trackingRecord());
    }

    @Test
    void 追跡があれば再設計の有人案件を高の優先度で_追跡番号と対象と理由を内容に入れて起票する() {
        saveTracking();

        handler.on(event("予約", "BOOKING_UNDER_AMENDMENT"));

        assertThat(serviceCases.cases.values()).singleElement().satisfies(serviceCase -> {
            assertThat(serviceCase.kind()).isEqualTo(ServiceCaseKind.REDESIGN);
            assertThat(serviceCase.priority()).isEqualTo(ServicePriority.HIGH);
            assertThat(serviceCase.cause())
                    .contains("再設計のずれ", "RC-2026-0001", "経路版 2", "予約", "予約が変更中", TRACKING_NUMBER.value());
        });
    }

    @Test
    void 追跡がなければ見積り相談の有人案件を高の優先度で荷主つきで起票する() {
        handler.on(event("見積り", "PREVIOUS_VERSION_MISMATCH"));

        assertThat(serviceCases.cases.values()).singleElement().satisfies(serviceCase -> {
            assertThat(serviceCase.kind()).isEqualTo(ServiceCaseKind.QUOTATION_CONSULTATION);
            assertThat(serviceCase.priority()).isEqualTo(ServicePriority.HIGH);
            assertThat(serviceCase.cause()).contains("再設計のずれ", "RC-2026-0001", "経路版 2", "見積り");
        });
    }

    @Test
    void 再配信でも同じ有人案件を重ねて起票しない() {
        handler.on(event("予約", "BOOKING_UNDER_AMENDMENT"));
        handler.on(event("予約", "BOOKING_UNDER_AMENDMENT"));

        assertThat(serviceCases.cases.values()).hasSize(1);
    }

    @Test
    void 対象や理由が違えば別の有人案件にする() {
        handler.on(event("予約", "BOOKING_UNDER_AMENDMENT"));
        handler.on(event("見積り", "PREVIOUS_VERSION_MISMATCH"));

        assertThat(serviceCases.cases.values()).hasSize(2);
    }

    @Test
    void 予約と追跡の同じ経路版と同じ理由の拒否は1件にまとめる() {
        saveTracking();

        handler.on(event("予約", "PREVIOUS_VERSION_MISMATCH"));
        handler.on(event("追跡", "PREVIOUS_VERSION_MISMATCH"));

        assertThat(serviceCases.cases.values()).hasSize(1);
    }

    @Test
    void 予約と追跡でも理由が違えば別の有人案件にする() {
        saveTracking();

        handler.on(event("予約", "PREVIOUS_VERSION_MISMATCH"));
        handler.on(event("追跡", "EXECUTED_LEG_CHANGED"));

        assertThat(serviceCases.cases.values()).hasSize(2);
    }

    @Test
    void 再設計の依頼を受けられなかったときは_案件の経路版が合意の経路版と違うことを内容に入れて起票する() {
        saveTracking();

        handler.on(event(
                RouteReassignmentRefused.TARGET_AMENDMENT_REDESIGN,
                RouteReassignmentRefused.REASON_AMENDMENT_REDESIGN_VERSION_MISMATCH));

        assertThat(serviceCases.cases.values())
                .singleElement()
                .satisfies(serviceCase -> assertThat(serviceCase.cause()).contains("再設計の依頼", "経路版が、予約が合意している経路版と違う"));
    }
}
