package com.example.cargotracker.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.identity.AdministrationFixtures;
import com.example.cargotracker.identity.IdentityLogins;
import com.example.cargotracker.identity.domain.model.aggregates.Company;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyRepository;
import com.example.cargotracker.identity.domain.model.aggregates.TotpCodeGenerator;
import com.example.cargotracker.identity.domain.model.aggregates.TotpCredential;
import com.example.cargotracker.identity.domain.model.aggregates.TotpCredentialRepository;
import com.example.cargotracker.identity.domain.model.aggregates.User;
import com.example.cargotracker.identity.domain.model.aggregates.UserRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.CompanyKind;
import com.example.cargotracker.identity.domain.model.valueobjects.EmailAddress;
import com.example.cargotracker.identity.domain.model.valueobjects.UserStatus;
import com.example.cargotracker.identity.infrastructure.crypto.AesGcmSecretCipher;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseNumberIssuer;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseRepository;
import com.example.cargotracker.routing.domain.model.aggregates.VoyageRepository;
import com.example.cargotracker.routing.domain.model.rules.RouteCandidateFinder;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteCargoCategory;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteSpecification;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseId;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * PERF-03（経路候補の算出。航海 500 件、候補 50 件以下で p95 3.0 秒以内）を PostgreSQL 18 で測る（Bolt 115。non_functional の PERF-03）。
 * S-06 の画面の経路（MockMvc。本物のフィルターの連なりと、password と TOTP でログインした経路設計者の session）で、算出の POST と、
 * 移り先の詳細の GET を合わせた時間を判定する。POST は算出と候補の保存のコミットまでを含む。
 *
 * <p>データの形: 航海 500 件のうち 110 件が出発地から目的地への 50 件の列（直行 10、2 区間 20、3 区間 20）を作り、残り 390 件は
 * 目的地に寄らない（探索の量だけを増やす）。実際の航路の形は決まっていないので（OQ-01）、値はこの形での値である。
 */
@Tag("performance")
@Tag("NFR-PERF-03")
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RouteCandidatePerformanceTest {

    private static final Logger LOG = LoggerFactory.getLogger(RouteCandidatePerformanceTest.class);

    private static final int VOYAGES = 500;
    private static final int DIRECT = 10;
    private static final int TWO_LEGS = 20;
    private static final int THREE_LEGS = 20;
    private static final int CANDIDATES = DIRECT + TWO_LEGS + THREE_LEGS;

    /** 案件に保存して画面に示す候補の上限（見つかった列のうち、到着の早い順）。 */
    private static final int PRESENTED = 20;

    /** 探索の量だけを増やす航海が巡る港の数と、1 航海の寄港の数。 */
    private static final int NOISE_PORTS = 20;

    private static final int NOISE_CALLS = 5;

    /** 測る回数（p95 は小さい順の 19 番目）と、測りに入れない最初の回数。 */
    private static final int RUNS = 20;

    private static final int WARM_UPS = 2;

    /** PERF-03 の判定（算出の POST と詳細の GET の合計の p95）。 */
    private static final Duration LIMIT = Duration.ofSeconds(3);

    private static final String ORIGIN = "JPTYO";
    private static final String DESTINATION = "NLRTM";
    private static final byte[] TOTP_SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Clock clock;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    CompanyRepository companies;

    @Autowired
    UserRepository users;

    @Autowired
    TotpCredentialRepository totpCredentials;

    @Autowired
    TotpCodeGenerator totpCodes;

    @Autowired
    AesGcmSecretCipher cipher;

    @Autowired
    RoutingCaseRepository routingCases;

    @Autowired
    RoutingCaseNumberIssuer numberIssuer;

    @Autowired
    VoyageRepository voyages;

    @Test
    void 航海500件で候補50件の算出と詳細の表示はp95で3秒以内() throws Exception {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        insertVoyages(now);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM routing.voyage", Integer.class))
                .isEqualTo(VOYAGES);

        CompanyId shipper = new CompanyId(UUID.randomUUID());
        RouteSpecification specification = new RouteSpecification(
                new Location(ORIGIN),
                new Location(DESTINATION),
                new UtcInstant(now.plus(365, ChronoUnit.DAYS)),
                RouteCargoCategory.GENERAL);
        String number = openCase(shipper, specification, now);
        Cookie session = new IdentityLogins(mvc, jdbc, totpCredentials, totpCodes, clock).login(routeDesigner(shipper));

        long loadStarted = System.nanoTime();
        var loaded = voyages.findCandidateVoyages(new UtcInstant(now));
        long loadFinished = System.nanoTime();
        int found = new RouteCandidateFinder()
                .find(specification, loaded, new UtcInstant(now))
                .size();
        long findFinished = System.nanoTime();
        LOG.info(
                "PERF-03 voyages={} candidates={} load-voyages={} find={} (breakdown, first run)",
                loaded.size(),
                found,
                seconds(loadFinished - loadStarted),
                seconds(findFinished - loadFinished));
        assertThat(found).isEqualTo(CANDIDATES);

        List<Long> calculations = new ArrayList<>();
        List<Long> pages = new ArrayList<>();
        List<Long> totals = new ArrayList<>();
        String url = "/staff/routing-cases/" + number;
        for (int run = 0; run < WARM_UPS + RUNS; run++) {
            long version = routingCases
                    .findByNumber(RoutingCaseNumber.parse(number))
                    .orElseThrow()
                    .aggregateVersion();
            long started = System.nanoTime();
            MvcResult calculated = mvc.perform(post(url + "/candidates")
                            .with(csrf())
                            .param("expectedVersion", String.valueOf(version))
                            .cookie(session))
                    .andReturn();
            long posted = System.nanoTime();
            MvcResult page = mvc.perform(get(url).cookie(session)).andReturn();
            long shown = System.nanoTime();
            assertThat(calculated.getResponse().getStatus()).isEqualTo(302);
            assertThat(page.getResponse().getStatus()).isEqualTo(200);
            if (run >= WARM_UPS) {
                calculations.add(posted - started);
                pages.add(shown - posted);
                totals.add(shown - started);
            }
        }
        assertThat(routingCases
                        .findByNumber(RoutingCaseNumber.parse(number))
                        .orElseThrow()
                        .routeVersion()
                        .candidates())
                .hasSize(PRESENTED);

        report("calculate", calculations);
        report("page", pages);
        report("total", totals);
        assertThat(Duration.ofNanos(percentile95(totals))).isLessThanOrEqualTo(LIMIT);
    }

    private static void report(String label, List<Long> nanos) {
        List<Long> sorted = nanos.stream().sorted().toList();
        LOG.info(
                "PERF-03 {} runs={} median={} p95={} max={} limit={}",
                label,
                sorted.size(),
                seconds(sorted.get(sorted.size() / 2)),
                seconds(percentile95(nanos)),
                seconds(sorted.getLast()),
                seconds(LIMIT.toNanos()));
    }

    private static long percentile95(List<Long> nanos) {
        return nanos.stream().sorted().toList().get((int) Math.ceil(nanos.size() * 0.95) - 1);
    }

    private static String seconds(long nanos) {
        return "%.3fs".formatted(nanos / 1_000_000_000.0);
    }

    /** 列を作る 110 件と、目的地に寄らない 390 件。 */
    private void insertVoyages(Instant now) {
        Instant start = now.plus(10, ChronoUnit.DAYS);
        int number = 0;
        for (int i = 0; i < DIRECT; i++) {
            insertVoyage(number++, now, start.plus(i, ChronoUnit.HOURS), 20, ORIGIN, DESTINATION);
        }
        for (int i = 0; i < TWO_LEGS; i++) {
            String hub = port('A', i);
            insertVoyage(number++, now, start.plus(i, ChronoUnit.HOURS), 5, ORIGIN, hub);
            insertVoyage(number++, now, start.plus(10, ChronoUnit.DAYS), 10, hub, DESTINATION);
        }
        for (int i = 0; i < THREE_LEGS; i++) {
            String first = port('B', i);
            String second = port('C', i);
            insertVoyage(number++, now, start.plus(i, ChronoUnit.HOURS), 5, ORIGIN, first);
            insertVoyage(number++, now, start.plus(10, ChronoUnit.DAYS), 5, first, second);
            insertVoyage(number++, now, start.plus(20, ChronoUnit.DAYS), 10, second, DESTINATION);
        }
        for (int i = 0; number < VOYAGES; i++) {
            String[] calls = new String[NOISE_CALLS];
            for (int call = 0; call < NOISE_CALLS; call++) {
                // 10 件に 1 件は出発地から出る
                calls[call] = call == 0 && i % 10 == 0 ? ORIGIN : port('N', (i + call * (1 + i % 7)) % NOISE_PORTS);
            }
            insertVoyage(number++, now, start.plus(i % 60, ChronoUnit.DAYS), 3, calls);
        }
    }

    /** {@code departure} に最初の港を出て、{@code daysPerLeg} 日ごとに次の港に着き、翌日に出る航海。 */
    private void insertVoyage(int number, Instant acquiredAt, Instant departure, int daysPerLeg, String... ports) {
        String voyageNumber = "P03-%03d".formatted(number);
        jdbc.update(
                "INSERT INTO routing.voyage (voyage_number, adopted_info_version, source_kind, source_ref,"
                        + " acquired_at, version, updated_at) VALUES (?, ?, 'MANUAL_ENTRY', 'テスト', ?, 0, ?)",
                voyageNumber,
                voyageNumber + "@1",
                acquiredAt.atOffset(ZoneOffset.UTC),
                acquiredAt.atOffset(ZoneOffset.UTC));
        Instant leaving = departure;
        Instant arrived = null;
        for (int call = 0; call < ports.length; call++) {
            boolean last = call == ports.length - 1;
            jdbc.update(
                    "INSERT INTO routing.port_call VALUES (?, ?, ?, ?, ?)",
                    voyageNumber,
                    call + 1,
                    ports[call],
                    arrived == null ? null : arrived.atOffset(ZoneOffset.UTC),
                    last ? null : leaving.atOffset(ZoneOffset.UTC));
            arrived = leaving.plus(daysPerLeg, ChronoUnit.DAYS);
            leaving = arrived.plus(1, ChronoUnit.DAYS);
        }
    }

    /** 列ごと・用途ごとに違う UN/LOCODE（{@code XX}、用途の英字、番号の 2 字）。 */
    private static String port(char group, int index) {
        return "XX" + group + (char) ('A' + index / 26) + (char) ('A' + index % 26);
    }

    /** 経路設計案件を、DE-16 の処理を通さずに保存する（テストの準備）。 */
    private String openCase(CompanyId shipper, RouteSpecification specification, Instant now) {
        RoutingCase routingCase = RoutingCase.open(
                new RoutingCaseId(UUID.randomUUID()),
                numberIssuer.next(2086),
                UUID.randomUUID(),
                "TR-2086-0001",
                1,
                UUID.randomUUID(),
                List.of(),
                specification,
                new UtcInstant(now),
                new UtcInstant(now.plus(30, ChronoUnit.DAYS)),
                UUID.randomUUID(),
                shipper);
        routingCases.save(routingCase);
        return routingCase.number().text();
    }

    private String routeDesigner(CompanyId assigned) {
        Company operator = Company.of(new CompanyId(UUID.randomUUID()), "A 社", CompanyKind.OPERATOR, true);
        companies.add(operator);
        String email = "route-performance-" + UUID.randomUUID() + "@example.com";
        UserId userId = new UserId(UUID.randomUUID());
        users.add(User.of(
                userId,
                operator.id(),
                EmailAddress.of(email),
                "経路 設計",
                passwordEncoder.encode(IdentityLogins.PASSWORD),
                UserStatus.ACTIVE,
                Set.of(Role.ROUTE_DESIGNER)));
        totpCredentials.add(TotpCredential.enroll(
                userId, cipher.encrypt(TOTP_SECRET.clone(), userId), new UtcInstant(clock.instant())));
        AdministrationFixtures.assignCompany(jdbc, userId, assigned);
        return email;
    }
}
