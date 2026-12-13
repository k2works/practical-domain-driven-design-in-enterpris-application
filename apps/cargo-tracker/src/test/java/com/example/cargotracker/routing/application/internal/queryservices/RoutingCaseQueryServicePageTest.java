package com.example.cargotracker.routing.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.example.cargotracker.routing.acceptance.InMemoryRoutingCaseRepository;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseRepository;
import com.example.cargotracker.routing.domain.model.aggregates.VoyageRepository;
import com.example.cargotracker.routing.domain.model.rules.InfoFreshnessPolicy;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteCargoCategory;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteSpecification;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseId;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseSummary;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * 経路設計案件の一覧（S-05）のページ分割（#57。SCL-04 の量の 25,000 件を全件描画すると 1 回の表示に 20 秒、13 MB かかった）。1 ページ
 * {@link RoutingCaseQueryService#PAGE_SIZE} 件で、範囲外の頁は端の頁に丸める。件数も頁も担当企業の範囲の中だけで数える。
 */
class RoutingCaseQueryServicePageTest {

    private static final CompanyId SHIPPER = new CompanyId(UUID.randomUUID());
    private static final CompanyId OTHER = new CompanyId(UUID.randomUUID());
    private static final Instant BASE = Instant.parse("2026-10-05T01:00:00Z");

    private final InMemoryRoutingCaseRepository repository = new InMemoryRoutingCaseRepository();
    private final RoutingCaseQueryService service = new RoutingCaseQueryService(
            repository,
            new RoutingCaseScope(repository),
            mock(VoyageRepository.class),
            new InfoFreshnessPolicy(Duration.ofHours(24)));

    /** 見積有効期限が連番の分だけ後ろの案件を 1 件入れる（期限の近い順＝連番の小さい順）。 */
    private void open(CompanyId shipper, int sequence) {
        UtcInstant requestedAt = new UtcInstant(BASE);
        repository.save(RoutingCase.open(
                new RoutingCaseId(UUID.randomUUID()),
                new RoutingCaseNumber(2026, sequence),
                UUID.randomUUID(),
                "TR-2026-" + sequence,
                1,
                UUID.randomUUID(),
                List.of(),
                new RouteSpecification(
                        new Location("JPTYO"),
                        new Location("NLRTM"),
                        new UtcInstant(BASE.plus(Duration.ofDays(30))),
                        RouteCargoCategory.GENERAL),
                requestedAt,
                new UtcInstant(BASE.plus(Duration.ofDays(1)).plusSeconds(sequence)),
                UUID.randomUUID(),
                shipper));
    }

    private void openMany(CompanyId shipper, int from, int count) {
        IntStream.range(from, from + count).forEach(sequence -> open(shipper, sequence));
    }

    private static AuthenticatedActor designer(CompanyId... shippers) {
        return AuthenticatedActorFixture.routeDesignerHandling(new UserId(UUID.randomUUID()), shippers);
    }

    @Test
    void 件数が頁の大きさを超えると頁に分け期限の近い順の窓を返す() {
        openMany(SHIPPER, 1, 120);

        RoutingCasePage first = service.listPage(designer(SHIPPER), 1);
        RoutingCasePage second = service.listPage(designer(SHIPPER), 2);
        RoutingCasePage third = service.listPage(designer(SHIPPER), 3);

        assertThat(RoutingCaseQueryService.PAGE_SIZE).isEqualTo(50);
        assertThat(first.total()).isEqualTo(120);
        assertThat(first.pageCount()).isEqualTo(3);
        assertThat(first.items()).hasSize(50);
        assertThat(first.items().getFirst().number()).as("見積有効期限の近い順").isEqualTo(new RoutingCaseNumber(2026, 1));
        assertThat(second.items()).hasSize(50);
        assertThat(second.items().getFirst().number()).isEqualTo(new RoutingCaseNumber(2026, 51));
        assertThat(third.items()).hasSize(20);
        assertThat(third.items().getLast().number()).isEqualTo(new RoutingCaseNumber(2026, 120));
        assertThat(first.hasPrevious()).isFalse();
        assertThat(first.hasNext()).isTrue();
        assertThat(third.hasPrevious()).isTrue();
        assertThat(third.hasNext()).isFalse();
        assertThat(second.firstNumber()).isEqualTo(51);
        assertThat(second.lastNumber()).isEqualTo(100);
    }

    @Test
    void 範囲外の頁は端の頁に丸める() {
        openMany(SHIPPER, 1, 120);

        assertThat(service.listPage(designer(SHIPPER), 0).page())
                .as("0 以下は 1 頁目")
                .isEqualTo(1);
        assertThat(service.listPage(designer(SHIPPER), -5).page()).isEqualTo(1);
        RoutingCasePage beyond = service.listPage(designer(SHIPPER), 99);
        assertThat(beyond.page()).as("大きすぎる頁は最後の頁").isEqualTo(3);
        assertThat(beyond.items()).hasSize(20);
    }

    @Test
    void 案件がなければ1頁目で空を返し頁の数は1にする() {
        RoutingCasePage empty = service.listPage(designer(SHIPPER), 1);

        assertThat(empty.items()).isEmpty();
        assertThat(empty.page()).isEqualTo(1);
        assertThat(empty.pageCount()).isEqualTo(1);
        assertThat(empty.total()).isZero();
        assertThat(empty.hasPrevious()).isFalse();
        assertThat(empty.hasNext()).isFalse();
        assertThat(empty.firstNumber()).isZero();
    }

    @Test
    void 担当範囲の外の案件は件数にも頁にも含めない() {
        openMany(SHIPPER, 1, 50);
        openMany(OTHER, 1000, 5);

        RoutingCasePage page = service.listPage(designer(SHIPPER), 1);

        assertThat(page.pageCount()).as("ちょうど頁の大きさなら頁は 1 つ").isEqualTo(1);
        assertThat(page.total()).isEqualTo(50);
        assertThat(page.items())
                .extracting(RoutingCaseSummary::number)
                .doesNotContain(new RoutingCaseNumber(2026, 1000));
    }

    @Test
    void 担当企業がなければ読まずに空の頁を返す() {
        RoutingCaseRepository mocked = mock(RoutingCaseRepository.class);
        RoutingCaseQueryService unassigned = new RoutingCaseQueryService(
                mocked,
                new RoutingCaseScope(mocked),
                mock(VoyageRepository.class),
                new InfoFreshnessPolicy(Duration.ofHours(24)));

        RoutingCasePage page = unassigned.listPage(designer(), 1);

        assertThat(page.items()).isEmpty();
        assertThat(page.total()).isZero();
        org.mockito.Mockito.verifyNoInteractions(mocked);
    }
}
