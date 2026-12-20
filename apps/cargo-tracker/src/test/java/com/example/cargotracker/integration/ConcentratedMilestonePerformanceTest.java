package com.example.cargotracker.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.externaldata.application.internal.commandservices.IngestionService;
import com.example.cargotracker.externaldata.domain.model.valueobjects.Classification;
import com.example.cargotracker.externaldata.interfaces.file.CsvFileKind;
import com.example.cargotracker.externaldata.interfaces.file.IngestFileCommandAssembler;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.tracking.domain.model.TrackingFixture;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecord;
import com.example.cargotracker.tracking.domain.model.aggregates.TrackingRecordRepository;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 同じ追跡番号に主要実績が集中する取込（DE-13）を PostgreSQL 18 で測る（Bolt 115。non_functional の PERF-06 の量の 1 万行）。
 * 追跡の listener は追跡番号の行を押さえて直列になり、1 件ごとに追跡記録と全部の実績を読むので、件数が増えるほど 1 件が遅くなる。
 *
 * <p>時間の目標はないので、時間は記録だけにし、「発行記録がすべて完了し、下書きが件数と一致する」で判定する。完了の数が 2 分のあいだ
 * 増えないか、30 分を超えたら打ち切る（未完了の発行記録は再起動まで配り直されないので、待っても増えない）。
 */
@Tag("performance")
@Tag("NFR-PERF-06")
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ConcentratedMilestonePerformanceTest {

    private static final Logger LOG = LoggerFactory.getLogger(ConcentratedMilestonePerformanceTest.class);

    private static final Duration LIMIT = Duration.ofMinutes(30);
    private static final Duration STALL_LIMIT = Duration.ofMinutes(2);

    private final AuthenticatedActor steward = new AuthenticatedActor(
            new UserId(UUID.randomUUID()),
            new CompanyId(UUID.randomUUID()),
            Set.of(Role.DATA_STEWARD),
            "データ責任者",
            "運営会社");

    @Autowired
    IngestionService ingestionService;

    @Autowired
    TrackingRecordRepository trackingRecords;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Clock clock;

    @ParameterizedTest(name = "{0} 行")
    @ValueSource(ints = {1_000, 10_000})
    void 同じ追跡番号の行がすべて下書きになり発行記録が完了する(int rows) throws InterruptedException {
        TrackingNumber number = startedNumber(rows);
        UUID sourceId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO external_data.data_source (id, provider, record_type, approval_status, version)"
                        + " VALUES (?, ?, 'MILESTONE', 'APPROVED', 0)",
                sourceId,
                "運送会社-" + UUID.randomUUID());
        try {
            var acquiredAt = clock.instant().minus(Duration.ofMinutes(30)).truncatedTo(ChronoUnit.SECONDS);
            byte[] csv = ExternalDataIngestionConnectionTest.csv(
                    ExternalDataIngestionConnectionTest.MILESTONE_HEADER,
                    rows,
                    row -> "C-%d-%05d,1,%s,%s,DEPARTURE,JPTYO,%s"
                            .formatted(rows, row, acquiredAt, number.value(), acquiredAt));

            long started = System.nanoTime();
            var result = ExternalDataIngestionConnectionTest.ingested(ingestionService.ingest(
                    steward, IngestFileCommandAssembler.assemble(sourceId, CsvFileKind.MILESTONE, csv)));
            long ingested = System.nanoTime();
            assertThat(result.countOf(Classification.ADOPTED)).isEqualTo(rows);
            LOG.info("PERF-06 concentrated rows={} ingest={}", rows, seconds(ingested - started));

            int completed = awaitDelivery(number, rows, ingested);
            int drafts = count("SELECT COUNT(*) FROM tracking.milestone WHERE tracking_number = ?", number.value());
            LOG.info(
                    "PERF-06 concentrated rows={} completed={} drafts={} delivery={} (reference, no target)",
                    rows,
                    completed,
                    drafts,
                    seconds(System.nanoTime() - ingested));

            assertThat(completed).isEqualTo(rows);
            assertThat(drafts).isEqualTo(rows);
        } finally {
            jdbc.update("UPDATE external_data.data_source SET approval_status = 'SUSPENDED' WHERE id = ?", sourceId);
        }
    }

    /** 追跡の listener の発行記録が完了するのを待ち、完了の数を返す。1,000 件ごとに経過の時間をログに出す。 */
    private int awaitDelivery(TrackingNumber number, int rows, long since) throws InterruptedException {
        int completed = 0;
        int reported = 0;
        long progressed = System.nanoTime();
        while (completed < rows
                && System.nanoTime() - since < LIMIT.toNanos()
                && System.nanoTime() - progressed < STALL_LIMIT.toNanos()) {
            Thread.sleep(2_000);
            int now = count(
                    "SELECT COUNT(*) FROM platform.event_publication WHERE listener_id LIKE ?"
                            + " AND serialized_event LIKE ? AND completion_date IS NOT NULL",
                    "%ExternalMilestoneEventHandler%",
                    "%" + number.value() + "%");
            if (now > completed) {
                completed = now;
                progressed = System.nanoTime();
            }
            if (completed / 1_000 > reported) {
                reported = completed / 1_000;
                LOG.info(
                        "PERF-06 concentrated rows={} progress completed={} elapsed={}",
                        rows,
                        completed,
                        seconds(System.nanoTime() - since));
            }
        }
        return completed;
    }

    private TrackingNumber startedNumber(int rows) {
        TrackingNumber number = new TrackingNumber(rows == 1_000 ? "CTPERFAAAAAAAA" : "CTPERFBBBBBBBB");
        TrackingRecord trackingRecord = TrackingRecord.start(
                        number,
                        UUID.randomUUID(),
                        new CompanyId(UUID.randomUUID()),
                        new CompanyId(UUID.randomUUID()),
                        TrackingFixture.schedule(),
                        TrackingFixture.STARTED_AT)
                .trackingRecord();
        transactionTemplate.executeWithoutResult(status -> trackingRecords.save(trackingRecord));
        return number;
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private static String seconds(long nanos) {
        return "%.1fs".formatted(nanos / 1_000_000_000.0);
    }
}
