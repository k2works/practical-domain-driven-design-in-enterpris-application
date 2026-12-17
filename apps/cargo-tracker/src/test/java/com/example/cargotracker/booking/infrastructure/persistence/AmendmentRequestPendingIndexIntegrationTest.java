package com.example.cargotracker.booking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.booking.domain.model.BookingFixture;
import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingTerms;
import com.example.cargotracker.booking.domain.model.valueobjects.ProcessedCommand;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.CommandId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 承認待ちの変更・取消申請は予約につき 1 件まで（B-INV-13）を、DB の部分一意索引でも守ることを PostgreSQL で確かめる
 * （W11 の M-15。Bolt 81）。集約の規則（予約の行のロックと版）が破れても、承認待ちが 2 件にならない最後の防御。
 * 申請は集約を通さず直接入れる（索引だけを確かめる）。テストごとに新しい予約を使い、データを共有しない。
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AmendmentRequestPendingIndexIntegrationTest {

    private static final Instant NOW = Instant.parse("2084-02-05T03:00:00Z");

    @Autowired
    MyBatisBookingRepository repository;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbc;

    private final Random random = new Random();

    @Test
    void 同じ予約の承認待ちの2件目はDBが拒む() {
        UUID booking = savedBooking();
        insert(booking, 1, "PENDING");

        assertThatThrownBy(() -> insert(booking, 2, "PENDING"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ux_amendment_request_pending");
    }

    @Test
    void 別の予約の承認待ちは同時に持てる() {
        UUID first = savedBooking();
        UUID second = savedBooking();

        assertThatCode(() -> {
                    insert(first, 1, "PENDING");
                    insert(second, 1, "PENDING");
                })
                .doesNotThrowAnyException();
    }

    @Test
    void 判断済みと引き継ぎ済みの申請は同じ予約にいくつあっても入る() {
        UUID booking = savedBooking();
        insert(booking, 1, "APPROVED");
        insert(booking, 2, "REJECTED");
        insert(booking, 3, "REJECTED");
        insert(booking, 4, "ESCALATED");
        insert(booking, 5, "ESCALATED");

        insert(booking, 6, "PENDING");
        assertThat(count(booking)).isEqualTo(6);
    }

    @Test
    void 承認待ちが判断された後は次の承認待ちが入る() {
        UUID booking = savedBooking();
        insert(booking, 1, "PENDING");
        jdbc.update(
                "UPDATE booking.amendment_request SET status = 'APPROVED', decided_by = ?, decided_at = now()"
                        + " WHERE booking_id = ? AND request_no = 1",
                UUID.randomUUID(),
                booking);

        insert(booking, 2, "PENDING");

        assertThat(count(booking)).isEqualTo(2);
    }

    /**
     * 配備の前の重複の確認の SQL（移行の説明と計画 Bolt 81 に載せたもの）が、重複のある予約だけを返すことを確かめる。
     * 索引のある本物の表には重複を入れられないので、索引を持たない一時表（LIKE は索引を写さない）で動かす。
     */
    @Test
    void 配備前の重複の確認のSQLは承認待ちが2件以上ある予約だけを返す() {
        UUID duplicated = UUID.randomUUID();
        UUID single = UUID.randomUUID();

        var rows = transactionTemplate.execute(status -> {
            jdbc.execute("CREATE TEMP TABLE amendment_request_copy (LIKE booking.amendment_request) ON COMMIT DROP");
            for (UUID booking : new UUID[] {duplicated, duplicated, single}) {
                jdbc.update(
                        "INSERT INTO amendment_request_copy (id, booking_id, request_no, kind, status, requested_by,"
                                + " requested_at, reason) VALUES (?, ?, 1, 'CANCELLATION', 'PENDING', ?, now(), '理由')",
                        UUID.randomUUID(),
                        booking,
                        UUID.randomUUID());
            }
            return jdbc.queryForList("SELECT booking_id, count(*) FROM amendment_request_copy"
                    + " WHERE status = 'PENDING' GROUP BY booking_id HAVING count(*) > 1");
        });

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst()).containsEntry("booking_id", duplicated);
    }

    private void insert(UUID booking, int requestNo, String status) {
        switch (status) {
            case "PENDING" ->
                jdbc.update(
                        "INSERT INTO booking.amendment_request (id, booking_id, request_no, kind, status, requested_by,"
                                + " requested_at, reason) VALUES (?, ?, ?, 'CANCELLATION', 'PENDING', ?, now(), '理由')",
                        UUID.randomUUID(),
                        booking,
                        requestNo,
                        UUID.randomUUID());
            case "ESCALATED" ->
                jdbc.update(
                        "INSERT INTO booking.amendment_request (id, booking_id, request_no, kind, status, requested_by,"
                                + " requested_at, reason, decided_at, service_case_number) VALUES (?, ?, ?, 'CANCELLATION',"
                                + " 'ESCALATED', ?, now(), '理由', now(), ?)",
                        UUID.randomUUID(),
                        booking,
                        requestNo,
                        UUID.randomUUID(),
                        "SC-2084-" + (100000 + random.nextInt(900000)));
            default ->
                jdbc.update(
                        "INSERT INTO booking.amendment_request (id, booking_id, request_no, kind, status, requested_by,"
                                + " requested_at, reason, decided_by, decided_at, decision_note) VALUES (?, ?, ?,"
                                + " 'CANCELLATION', ?, ?, now(), '理由', ?, now(), '判断')",
                        UUID.randomUUID(),
                        booking,
                        requestNo,
                        status,
                        UUID.randomUUID(),
                        UUID.randomUUID());
        }
    }

    private int count(UUID booking) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM booking.amendment_request WHERE booking_id = ?", Integer.class, booking);
    }

    /** テストごとに新しい予約（2084 年。ほかのテストと重ならない）。 */
    private UUID savedBooking() {
        BookingTerms base = BookingFixture.terms();
        BookingTerms terms = new BookingTerms(
                UUID.randomUUID(),
                base.transportRequestVersionNo(),
                "TR-2084-" + (100000 + random.nextInt(900000)),
                UUID.randomUUID(),
                1,
                base.shipperCompanyId(),
                base.consigneeCompanyId(),
                base.routingCaseNumber(),
                base.routeVersionNo(),
                base.cargoCategory(),
                base.cargoSummary(),
                base.shipperApproverId());
        Booking booking = Booking.confirm(
                        new BookingId(UUID.randomUUID()),
                        BookingFixture.allConditions(),
                        terms,
                        TrackingNumber.generate(random),
                        BookingFixture.SALES,
                        new UtcInstant(NOW.minusSeconds(60)))
                .booking();
        transactionTemplate.executeWithoutResult(status -> repository.save(
                booking,
                BookingFixture.SALES,
                new ProcessedCommand(
                        CommandId.random(), "hash", booking.id(), booking.trackingNumber(), new UtcInstant(NOW))));
        return booking.id().value();
    }
}
