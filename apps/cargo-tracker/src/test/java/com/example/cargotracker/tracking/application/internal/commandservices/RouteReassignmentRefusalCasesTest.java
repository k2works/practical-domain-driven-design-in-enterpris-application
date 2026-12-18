package com.example.cargotracker.tracking.application.internal.commandservices;

import static com.example.cargotracker.tracking.domain.model.TrackingFixture.SHIPPER;
import static com.example.cargotracker.tracking.domain.model.TrackingFixture.TRACKING_NUMBER;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.domain.model.aggregates.CountingServiceCaseNumberIssuer;
import com.example.cargotracker.tracking.domain.model.aggregates.InMemoryServiceCaseRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.BusinessCalendar;
import com.example.cargotracker.tracking.domain.model.valueobjects.BusinessDay;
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

/** 再設計のずれの有人案件の起票元のキー（Bolt 109-2。レビュー F-9）。同じ原因は、どの入口から起票しても 1 件にする。 */
class RouteReassignmentRefusalCasesTest {

    private static final UserId OPERATOR = new UserId(UUID.randomUUID());
    private static final String CASE_NUMBER = "RC-2026-0001";

    private final InMemoryServiceCaseRepository serviceCases = new InMemoryServiceCaseRepository();
    private final RouteReassignmentRefusalCases refusalCases =
            new RouteReassignmentRefusalCases(new SystemServiceCaseOpener(
                    serviceCases,
                    new CountingServiceCaseNumberIssuer(),
                    (from, to) -> calendar(),
                    Clock.fixed(Instant.parse("2026-11-02T01:00:00Z"), ZoneOffset.UTC)));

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

    @Test
    void 再設計の確定の入口と取りやめの戻しの入口から同じ原因を起票しても有人案件は1件() {
        // 再設計の確定を受けた追跡（TrackingRouteRedesignEventHandler）。対象は「追跡」
        refusalCases.open(
                CASE_NUMBER,
                2,
                1,
                "追跡",
                "EXECUTED_LEG_CHANGED",
                SHIPPER,
                TRACKING_NUMBER,
                OPERATOR,
                "。影響する追跡番号 " + TRACKING_NUMBER.value());

        // 予約の変更の取りやめで予定を戻す追跡（TrackingScheduleRestoreService）。対象は「追跡（変更の取りやめ）」
        refusalCases.open(
                CASE_NUMBER,
                2,
                1,
                "追跡（変更の取りやめ）",
                "EXECUTED_LEG_CHANGED",
                SHIPPER,
                TRACKING_NUMBER,
                OPERATOR,
                "。影響する追跡番号 " + TRACKING_NUMBER.value());

        assertThat(serviceCases.cases.values()).hasSize(1);
    }
}
