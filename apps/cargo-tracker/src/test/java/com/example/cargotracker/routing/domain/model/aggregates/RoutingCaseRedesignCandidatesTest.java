package com.example.cargotracker.routing.domain.model.aggregates;

import static com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseConfirmationTest.ROUTE_DESIGNER;
import static com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseConfirmationTest.SINGAPORE_8H;
import static com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseTest.ROTTERDAM;
import static com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseTest.SINGAPORE;
import static com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseTest.TOKYO;
import static com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseTest.at;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.routing.domain.model.entities.RouteCandidate;
import com.example.cargotracker.routing.domain.model.entities.RouteVersion;
import com.example.cargotracker.routing.domain.model.rules.ConstraintEvaluator;
import com.example.cargotracker.routing.domain.model.rules.InfoFreshnessPolicy;
import com.example.cargotracker.routing.domain.model.rules.RouteCandidateFinder;
import com.example.cargotracker.routing.domain.model.valueobjects.CandidateCalculation;
import com.example.cargotracker.routing.domain.model.valueobjects.ConstraintEvaluation;
import com.example.cargotracker.routing.domain.model.valueobjects.DecisionRationale;
import com.example.cargotracker.routing.domain.model.valueobjects.Leg;
import com.example.cargotracker.routing.domain.model.valueobjects.PortCall;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignReasonCode;
import com.example.cargotracker.routing.domain.model.valueobjects.RedesignRecord;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteConfirmation;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteSpecification;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteVersionStatus;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 再設計の版の新候補の算出と確定（US-08 AC2・AC1。Bolt 84）。旧版（再設計要）は V-FEED（東京 → シンガポール、10-08T00:00Z 出発）と
 * V-CONN（シンガポール → ロッテルダム、10-09T10:00Z 出発）を確定した版。実行済みは区間の出発予定が判定時刻と同時刻か前。
 */
class RoutingCaseRedesignCandidatesTest {

    private static final InfoFreshnessPolicy FRESHNESS = new InfoFreshnessPolicy(Duration.ofDays(10));
    private static final UtcInstant ACQUIRED_AT = at("2026-10-09T04:00:00Z");
    private static final List<Voyage> VOYAGES = List.of(
            new Voyage(
                    "V-FEED",
                    List.of(
                            new PortCall(TOKYO, null, at("2026-10-08T00:00:00Z")),
                            new PortCall(SINGAPORE, at("2026-10-09T00:00:00Z"), null)),
                    "V-FEED@1",
                    ACQUIRED_AT),
            new Voyage(
                    "V-CONN",
                    List.of(
                            new PortCall(SINGAPORE, null, at("2026-10-09T10:00:00Z")),
                            new PortCall(ROTTERDAM, at("2026-10-30T00:00:00Z"), null)),
                    "V-CONN@1",
                    ACQUIRED_AT));
    private static final Leg FEED = new Leg(
            "V-FEED",
            TOKYO,
            SINGAPORE,
            at("2026-10-08T00:00:00Z"),
            at("2026-10-09T00:00:00Z"),
            "V-FEED@1",
            ACQUIRED_AT);
    private static final Leg CONN = new Leg(
            "V-CONN",
            SINGAPORE,
            ROTTERDAM,
            at("2026-10-09T10:00:00Z"),
            at("2026-10-30T00:00:00Z"),
            "V-CONN@1",
            ACQUIRED_AT);

    private final RouteCandidateFinder finder = new RouteCandidateFinder();
    private final ConstraintEvaluator evaluator = new ConstraintEvaluator();

    @Test
    void 出発済みの区間は変えず未実行区間だけで候補を作り案件の経路条件と由来は変わらない() {
        RoutingCase routingCase = redesignStarted();
        RouteSpecification specification = routingCase.specification();

        CandidateCalculation calculation = calculate(routingCase, "2026-10-09T05:00:00Z");

        RouteVersion latest = routingCase.routeVersion();
        assertThat(calculation.found()).isEqualTo(1);
        assertThat(latest.status()).isEqualTo(RouteVersionStatus.CANDIDATES_PRESENTED);
        assertThat(latest.candidates().getFirst().legs().getFirst()).isEqualTo(FEED);
        assertThat(latest.candidates().getFirst().legs())
                .extracting(Leg::voyageNumber)
                .containsExactly("V-FEED", "V-CONN");
        assertThat(latest.candidates().getFirst().evaluation().conforming()).isTrue();
        assertThat(latest.redesignOrigin()).isPresent();
        assertThat(routingCase.specification()).isEqualTo(specification);
        assertThat(routingCase.routeVersions().getFirst().status()).isEqualTo(RouteVersionStatus.REDESIGN_REQUIRED);
    }

    @Test
    void 実行済みの区間がすべてなら未実行区間がないので候補はできない() {
        RoutingCase routingCase = redesignStarted();

        CandidateCalculation calculation = calculate(routingCase, "2026-10-10T00:00:00Z");

        assertThat(calculation.found()).isZero();
        assertThat(routingCase.routeVersion().candidates()).isEmpty();
        assertThat(routingCase.routeVersion().redesignOrigin()).isPresent();
    }

    @Test
    void 再設計の版で候補がなければ候補なしのイベントに前の経路版の番号が載り_初回の算出では載らない() {
        RoutingCase redesign = redesignStarted();
        calculate(redesign, "2026-10-10T00:00:00Z");
        UtcInstant at = new UtcInstant(Instant.parse("2026-10-10T00:00:00Z"));

        assertThat(redesign.candidatesNotFound(new UserId(ROUTE_DESIGNER.userId()), at))
                .hasValueSatisfying(
                        event -> assertThat(event.previousRouteVersionNo()).isEqualTo(1));

        RoutingCase initial = RoutingCaseTest.open();
        initial.calculateCandidates(
                List.of(),
                List.of(RoutingCaseConfirmationTest.SINGAPORE_8H),
                RoutingCaseConfirmationTest.JUDGED_AT,
                new RouteCandidateFinder(),
                new ConstraintEvaluator(),
                new InfoFreshnessPolicy(Duration.ofHours(24)));
        assertThat(initial.candidatesNotFound(new UserId(ROUTE_DESIGNER.userId()), at))
                .hasValueSatisfying(
                        event -> assertThat(event.previousRouteVersionNo()).isNull());
    }

    /**
     * W13-C-1: 出発予定と判定時刻が同時刻の境界（`!departureAt.isAfter(judgedAt)`）。先頭の区間（V-FEED、10-08T00:00 出発）は、同時刻と後は
     * 実行済みで V-FEED を引き継いだ候補が 1 件、1 秒前は未実行で東京から探し直して 1 件（探す側は出発が判定時刻より後を条件にするので、
     * 同時刻で実行済みの判定を外すと候補が 0 件になって落ちる）。後ろの区間（V-CONN、10-09T10:00 出発）は、同時刻と後は実行済みで未実行区間がなく
     * 候補はできず、1 秒前は未実行で 1 件できる。
     */
    @ParameterizedTest
    @CsvSource({
        "2026-10-07T23:59:59Z, 1",
        "2026-10-08T00:00:00Z, 1",
        "2026-10-08T00:00:01Z, 1",
        "2026-10-09T09:59:59Z, 1",
        "2026-10-09T10:00:00Z, 0",
        "2026-10-09T10:00:01Z, 0",
    })
    void 出発予定と判定時刻の同時刻と前後で候補の数が境界どおりになる(String judgedAt, int candidates) {
        RoutingCase routingCase = redesignStarted();

        CandidateCalculation calculation = calculate(routingCase, judgedAt);

        assertThat(calculation.found()).isEqualTo(candidates);
        assertThat(routingCase.routeVersion().candidates()).hasSize(candidates);
    }

    @Test
    void 実行済みの区間が1つもなければ案件の経路条件で最初から候補を作る() {
        RoutingCase routingCase = redesignStarted();

        calculate(routingCase, "2026-10-07T00:00:00Z");

        // 東京から出る航海は V-FEED だけで、東京からロッテルダムの直行はない。V-FEED と V-CONN の積替えが 1 件できる
        assertThat(routingCase.routeVersion().candidates())
                .extracting(candidate -> candidate.legs().size())
                .containsExactly(2);
    }

    @Test
    void 新しい候補を確定すると旧版が旧版になり確定の記録と再設計要の記録が残り新しい版は由来を持つ() {
        RoutingCase routingCase = redesignStarted();
        calculate(routingCase, "2026-10-09T05:00:00Z");
        RouteVersion previous = routingCase.routeVersions().getFirst();

        routingCase.confirm(
                1,
                "V-CONN に切り替える。",
                ROUTE_DESIGNER,
                VOYAGES,
                List.of(SINGAPORE_8H),
                at("2026-10-09T06:00:00Z"),
                evaluator,
                FRESHNESS);

        RouteVersion superseded = routingCase.routeVersions().getFirst();
        assertThat(superseded.status()).isEqualTo(RouteVersionStatus.SUPERSEDED);
        assertThat(superseded.confirmation()).isEqualTo(previous.confirmation());
        assertThat(superseded.redesign()).isEqualTo(previous.redesign());
        assertThat(superseded.candidates()).isEqualTo(previous.candidates());
        assertThat(routingCase.supersededRouteVersion()).contains(superseded);
        RouteVersion latest = routingCase.routeVersion();
        assertThat(latest.status()).isEqualTo(RouteVersionStatus.CONFIRMED);
        assertThat(latest.redesignOrigin()).isPresent();
        assertThat(routingCase.confirmedRouteVersion()).contains(latest);
    }

    @Test
    void 実行済みの区間の航海の情報が変わっても未実行区間が同じなら確定できる() {
        RoutingCase routingCase = redesignStarted();
        calculate(routingCase, "2026-10-09T05:00:00Z");
        List<Voyage> executedUpdated =
                List.of(new Voyage("V-FEED", VOYAGES.getFirst().portCalls(), "V-FEED@2", ACQUIRED_AT), VOYAGES.get(1));

        routingCase.confirm(
                1,
                "V-CONN のまま確定する。",
                ROUTE_DESIGNER,
                executedUpdated,
                List.of(SINGAPORE_8H),
                at("2026-10-09T06:00:00Z"),
                evaluator,
                FRESHNESS);

        assertThat(routingCase.routeVersion().status()).isEqualTo(RouteVersionStatus.CONFIRMED);
    }

    private CandidateCalculation calculate(RoutingCase routingCase, String judgedAt) {
        return routingCase.calculateCandidates(
                VOYAGES, List.of(SINGAPORE_8H), at(judgedAt), finder, evaluator, FRESHNESS);
    }

    /** 旧版（再設計要。V-FEED と V-CONN を確定）に、再設計を始めた作成中の版を足した案件。 */
    private static RoutingCase redesignStarted() {
        RouteCandidate candidate = new RouteCandidate(
                1,
                List.of(FEED, CONN),
                new ConstraintEvaluation(CONN.arrivalAt(), List.of(), Duration.ofHours(2)),
                at("2026-10-07T03:00:00Z"));
        RouteVersion previous = new RouteVersion(
                1,
                RouteVersionStatus.REDESIGN_REQUIRED,
                List.of(candidate),
                at("2026-10-07T03:00:00Z"),
                1,
                new RouteConfirmation(
                        1, new DecisionRationale("接続に余裕がある。"), ROUTE_DESIGNER.userId(), at("2026-10-07T04:00:00Z")),
                new RedesignRecord(at("2026-10-08T12:00:00Z"), List.of(RedesignReasonCode.DEADLINE_EXCEEDED)));
        RoutingCase routingCase = RoutingCaseFixture.withRouteVersions(RoutingCaseTest.open(), List.of(previous));
        routingCase.startRedesign(ROUTE_DESIGNER);
        return RoutingCaseFixture.withRouteVersions(routingCase, routingCase.routeVersions());
    }
}
