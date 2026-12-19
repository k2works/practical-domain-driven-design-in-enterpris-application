package com.example.cargotracker.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.cargotracker.TestcontainersConfiguration;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * 追記専用の表を PostgreSQL の権限で守る（データモデル「追記専用」、運用要件 DA-02、ADR-007）。
 * 追記専用の表は、表の定義に印（COMMENT ON TABLE ... IS '<日本語名> [append-only]'）を付け、afterMigrate のコールバックが
 * 印の付いた表から UPDATE・DELETE を外す。印の付け忘れと外し忘れを、表の集合の一致で検出する。
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AppendOnlyGrantIntegrationTest {

    /** データモデルの「追記専用」の表のうち、作成済みのもの。表を足したらここにも足す。 */
    static final Set<String> APPEND_ONLY_TABLES = Set.of(
            "quotation.transport_request_version",
            "quotation.review_record",
            "quotation.required_document",
            "identity.audit_record",
            "identity.kpi_baseline",
            "booking.booking_version",
            "booking.processed_command",
            "external_data.stored_payload",
            "external_data.ingestion",
            "external_data.received_record",
            "external_data.received_record_decision",
            "external_data.adopted_value",
            "external_data.manual_entry",
            "tracking.rejected_milestone",
            "tracking.draft_revision",
            "tracking.service_case_source",
            "tracking.service_case_progress");

    /**
     * データモデルの「追記専用」の表のうち、状態などを UPDATE するので DELETE だけを外す表（印は {@code [no-delete]}。Bolt 26b）。
     * 表を足したらここにも足す。
     */
    static final Set<String> NO_DELETE_TABLES = Set.of(
            "tracking.milestone",
            "tracking.service_case_answer",
            "tracking.correction",
            "external_data.outage",
            "identity.access_grant");

    /** PostgreSQL のシステムのスキーマと、Flyway の履歴を置く public を除いたスキーマ（業務のスキーマと platform）。 */
    private static final String APPLICATION_SCHEMAS =
            "table_schema NOT IN ('pg_catalog', 'information_schema', 'public') AND table_schema NOT LIKE 'pg\\_%'";

    private static final String APP_PASSWORD = "cargo_tracker_app_test";
    private static final String INSUFFICIENT_PRIVILEGE = "42501";

    @Autowired
    DataSource dataSource;

    @Value("${spring.flyway.placeholders.appuser}")
    String appUser;

    private UUID transportRequestId;

    private Connection connectAsApplicationUser() throws SQLException {
        String url;
        try (Connection owner = dataSource.getConnection()) {
            url = owner.getMetaData().getURL();
        }
        return DriverManager.getConnection(url, appUser, APP_PASSWORD);
    }

    @BeforeEach
    void アプリケーション利用者で輸送要求と版を追加する() throws SQLException {
        transportRequestId = UUID.randomUUID();
        try (Connection connection = connectAsApplicationUser();
                PreparedStatement request = connection.prepareStatement("INSERT INTO quotation.transport_request"
                        + " (id, request_number, shipper_company_id, status, current_version_no, version)"
                        + " VALUES (?, ?, ?, 'UNDER_REVIEW', 1, 0)");
                PreparedStatement version = connection.prepareStatement(
                        "INSERT INTO quotation.transport_request_version"
                                + " (transport_request_id, version_no, consignee_company_id, origin_unlocode,"
                                + " destination_unlocode, arrival_deadline, cargo_category, package_type, package_count,"
                                + " gross_weight_kg, volume_m3, submitted_by, submitted_at)"
                                + " VALUES (?, 1, ?, 'JPTYO', 'NLRTM', ?, 'GENERAL', 'PALLET', 12, 8400, 32.5, ?, ?)")) {
            request.setObject(1, transportRequestId);
            // 業務番号の一意制約にほかのテストの番号とぶつからないよう、輸送要求ごとに別の連番（形式どおりの 8 桁）にする
            request.setString(2, "TR-2099-" + (10_000_000 + Math.floorMod(transportRequestId.hashCode(), 90_000_000)));
            request.setObject(3, UUID.randomUUID());
            request.executeUpdate();
            version.setObject(1, transportRequestId);
            version.setObject(2, UUID.randomUUID());
            version.setTimestamp(3, Timestamp.from(Instant.parse("2026-11-02T00:00:00Z")));
            version.setObject(4, UUID.randomUUID());
            version.setTimestamp(5, Timestamp.from(Instant.parse("2026-10-05T01:00:00Z")));
            version.executeUpdate();
        }
    }

    @Test
    void 追記専用の印の付いた表とアプリケーション利用者が更新できない表が一致する() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(appendOnlyMarkedTables(connection)).isEqualTo(APPEND_ONLY_TABLES);
            assertThat(tablesWithoutUpdatePrivilege(connection)).isEqualTo(APPEND_ONLY_TABLES);
        }
    }

    @Test
    void 削除禁止の印の付いた表とアプリケーション利用者が削除だけできない表が一致する() throws SQLException {
        Set<String> withoutDelete = new HashSet<>(APPEND_ONLY_TABLES);
        withoutDelete.addAll(NO_DELETE_TABLES);
        try (Connection connection = dataSource.getConnection()) {
            assertThat(noDeleteMarkedTables(connection)).isEqualTo(NO_DELETE_TABLES);
            assertThat(tablesWithoutPrivilege(connection, "DELETE")).isEqualTo(withoutDelete);
        }
    }

    @Test
    void アプリケーション利用者は主要実績を追加し状態を更新できるが削除できない() throws SQLException {
        String trackingNumber = "CT"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        Timestamp now = Timestamp.from(Instant.parse("2026-11-01T03:00:00Z"));
        // 消せない行を共有の DB に残さないよう、1 つのトランザクションで確かめて最後に戻す（Bolt 26b レビュー P-5）
        try (Connection connection = connectAsApplicationUser()) {
            connection.setAutoCommit(false);
            try (PreparedStatement trackingRecord = connection.prepareStatement("INSERT INTO tracking.tracking_record"
                    + " (tracking_number, booking_id, shipper_company_id, consignee_company_id, booking_status,"
                    + " routing_case_number, route_version_no, current_status, original_eta, latest_eta, version,"
                    + " created_at, updated_at)"
                    + " VALUES (?, ?, ?, ?, 'CONFIRMED', 'RC-2026-0001', 1, 'PICKUP_SCHEDULED', ?, ?, 0, ?, ?)")) {
                trackingRecord.setString(1, trackingNumber);
                trackingRecord.setObject(2, UUID.randomUUID());
                trackingRecord.setObject(3, UUID.randomUUID());
                trackingRecord.setObject(4, UUID.randomUUID());
                trackingRecord.setTimestamp(5, now);
                trackingRecord.setTimestamp(6, now);
                trackingRecord.setTimestamp(7, now);
                trackingRecord.setTimestamp(8, now);
                assertThat(trackingRecord.executeUpdate()).isEqualTo(1);
            }
            try (PreparedStatement milestone = connection.prepareStatement("INSERT INTO tracking.milestone"
                    + " (tracking_number, milestone_no, kind, location_unlocode, occurred_at, source_kind, source_ref,"
                    + " acquired_at, state, registered_by, registered_at)"
                    + " VALUES (?, 1, 'PICKUP', 'JPTYO', ?, 'FIELD_RECORD', 'F-118', ?, 'ADOPTED', ?, ?)")) {
                milestone.setString(1, trackingNumber);
                milestone.setTimestamp(2, now);
                milestone.setTimestamp(3, now);
                milestone.setObject(4, UUID.randomUUID());
                milestone.setTimestamp(5, now);
                assertThat(milestone.executeUpdate()).isEqualTo(1);
            }
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE tracking.milestone SET state = 'UNDER_REVIEW' WHERE tracking_number = ?")) {
                update.setString(1, trackingNumber);
                assertThat(update.executeUpdate()).isEqualTo(1);
            }
            try (PreparedStatement delete =
                    connection.prepareStatement("DELETE FROM tracking.milestone WHERE tracking_number = ?")) {
                delete.setString(1, trackingNumber);
                assertThatThrownBy(delete::executeUpdate)
                        .isInstanceOfSatisfying(
                                SQLException.class,
                                e -> assertThat(e.getSQLState()).isEqualTo(INSUFFICIENT_PRIVILEGE));
            }
            connection.rollback();
        }
    }

    /** Bolt 39g の行 27。拒否の記録は追記専用（消せない行を共有の DB に残さないよう、1 つのトランザクションで確かめて戻す）。 */
    @Test
    void Bolt39g_行27_アプリケーション利用者は拒否の記録を追加できるが更新も削除もできない() throws SQLException {
        Timestamp now = Timestamp.from(Instant.parse("2026-11-20T00:00:00Z"));
        try (Connection connection = connectAsApplicationUser()) {
            connection.setAutoCommit(false);
            try (PreparedStatement insert = connection.prepareStatement("INSERT INTO tracking.rejected_milestone"
                    + " (id, tracking_number, kind, location_unlocode, occurred_at, source_kind, source_ref, acquired_at,"
                    + " data_source_id, external_id, reason, recorded_at)"
                    + " VALUES (?, 'CTZZZZZZZZZZZZ', 'DEPARTURE', 'JPTYO', ?, 'EXTERNAL_RECORD', ?, ?, ?, 'MS-1',"
                    + " 'UNKNOWN_TRACKING_NUMBER', ?)")) {
                insert.setObject(1, UUID.randomUUID());
                insert.setTimestamp(2, now);
                insert.setString(3, UUID.randomUUID().toString());
                insert.setTimestamp(4, now);
                insert.setObject(5, UUID.randomUUID());
                insert.setTimestamp(6, now);
                assertThat(insert.executeUpdate()).isEqualTo(1);
            }
            for (String sql : new String[] {
                "UPDATE tracking.rejected_milestone SET external_id = '書き換え'", "DELETE FROM tracking.rejected_milestone"
            }) {
                Savepoint savepoint = connection.setSavepoint();
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    assertThatThrownBy(statement::executeUpdate)
                            .isInstanceOfSatisfying(
                                    SQLException.class,
                                    e -> assertThat(e.getSQLState()).isEqualTo(INSUFFICIENT_PRIVILEGE));
                }
                connection.rollback(savepoint);
            }
            connection.rollback();
        }
    }

    /**
     * 業務のスキーマを足したときに afterMigrate の GRANT の一覧に足し忘れると、アプリが権限不足で失敗する（Bolt 24 の A-11）。スキーマの一覧を
     * 名指しにせず、DB にあるスキーマ（PostgreSQL のシステムのスキーマを除く）のすべての表を、アプリケーション利用者が読めることを確かめる。
     */
    @Test
    void 業務のスキーマのすべての表をアプリケーション利用者が読める() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("SELECT table_schema || '.' || table_name"
                        + " FROM information_schema.tables WHERE " + APPLICATION_SCHEMAS
                        + " AND table_type = 'BASE TABLE'"
                        + " AND NOT has_table_privilege(?, table_schema || '.' || table_name, 'SELECT')")) {
            statement.setString(1, appUser);
            assertThat(collect(statement.executeQuery())).isEmpty();
        }
    }

    @Test
    void アプリケーション利用者は輸送要求版を読める() throws SQLException {
        try (Connection connection = connectAsApplicationUser();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT count(*) FROM quotation.transport_request_version WHERE transport_request_id = ?")) {
            statement.setObject(1, transportRequestId);
            try (ResultSet result = statement.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getInt(1)).isEqualTo(1);
            }
        }
    }

    @Test
    void アプリケーション利用者は輸送要求版を更新できない() throws SQLException {
        assertInsufficientPrivilege("UPDATE quotation.transport_request_version SET origin_unlocode = 'CNSHA'"
                + " WHERE transport_request_id = ?");
    }

    @Test
    void アプリケーション利用者は輸送要求版を削除できない() throws SQLException {
        assertInsufficientPrivilege("DELETE FROM quotation.transport_request_version WHERE transport_request_id = ?");
    }

    @Test
    void アプリケーション利用者は追記専用でない輸送要求を更新できる() throws SQLException {
        try (Connection connection = connectAsApplicationUser();
                PreparedStatement statement = connection.prepareStatement(
                        "UPDATE quotation.transport_request SET version = 1 WHERE id = ?")) {
            statement.setObject(1, transportRequestId);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        }
    }

    @Test
    void アプリケーション利用者は業務番号の採番の表を作って更新できる() throws SQLException {
        try (Connection connection = connectAsApplicationUser();
                PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO quotation.transport_request_number_counter (number_year, last_no) VALUES (2098, 0)");
                PreparedStatement update = connection.prepareStatement(
                        "UPDATE quotation.transport_request_number_counter SET last_no = last_no + 1 WHERE number_year = 2098")) {
            insert.executeUpdate();
            assertThat(update.executeUpdate()).isEqualTo(1);
        }
    }

    @Test
    void アプリケーション利用者は審査記録を追加できるが更新も削除もできない() throws SQLException {
        try (Connection connection = connectAsApplicationUser();
                PreparedStatement insert = connection.prepareStatement("INSERT INTO quotation.review_record"
                        + " (id, transport_request_id, version_no, decision, reviewer_id, rationale, decided_at)"
                        + " VALUES (?, ?, 1, 'APPROVED', ?, '確認した', ?)")) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, transportRequestId);
            insert.setObject(3, UUID.randomUUID());
            insert.setTimestamp(4, Timestamp.from(Instant.parse("2026-10-05T03:00:00Z")));
            assertThat(insert.executeUpdate()).isEqualTo(1);
        }
        assertInsufficientPrivilege(
                "UPDATE quotation.review_record SET rationale = '書き換え' WHERE transport_request_id = ?");
        assertInsufficientPrivilege("DELETE FROM quotation.review_record WHERE transport_request_id = ?");
    }

    @Test
    void アプリケーション利用者は予約版を追加できるが更新も削除もできない() throws SQLException {
        UUID bookingId = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.parse("2026-10-08T09:00:00Z"));
        try (Connection connection = connectAsApplicationUser()) {
            try (PreparedStatement booking = connection.prepareStatement("INSERT INTO booking.booking"
                    + " (id, tracking_number, transport_request_number, quotation_no, quotation_id, shipper_company_id,"
                    + " status, transport_phase, current_version_no, version, created_at, created_by, updated_at,"
                    + " updated_by)"
                    + " VALUES (?, ?, ?, 1, ?, ?, 'CONFIRMED', 'BEFORE_PICKUP', 1, 0, ?, ?, ?, ?)")) {
                UUID user = UUID.randomUUID();
                String bookingKey = bookingId.toString().replace("-", "").toUpperCase();
                booking.setObject(1, bookingId);
                booking.setString(2, "CT" + bookingKey.substring(0, 12));
                // 業務番号と見積り番号の一意制約（Bolt 24）に当たらないよう、業務番号は予約 ID から作る
                booking.setString(3, "TR-" + bookingKey.substring(0, 12));
                booking.setObject(4, UUID.randomUUID());
                booking.setObject(5, UUID.randomUUID());
                booking.setTimestamp(6, now);
                booking.setObject(7, user);
                booking.setTimestamp(8, now);
                booking.setObject(9, user);
                assertThat(booking.executeUpdate()).isEqualTo(1);
            }
            try (PreparedStatement version = connection.prepareStatement("INSERT INTO booking.booking_version"
                    + " (booking_id, booking_version_no, transport_request_id, transport_request_version_no,"
                    + " quotation_id, routing_case_number, route_version_no, consignee_company_id, cargo_category,"
                    + " cargo_summary, shipper_approver_id, confirmed_by, committed_at)"
                    + " VALUES (?, 1, ?, 1, ?, ?, 1, ?, 'GENERAL', '一般貨物', ?, ?, ?)")) {
                version.setObject(1, bookingId);
                version.setObject(2, transportRequestId);
                version.setObject(3, UUID.randomUUID());
                version.setString(4, "RC-2026-0001");
                version.setObject(5, UUID.randomUUID());
                version.setObject(6, UUID.randomUUID());
                version.setObject(7, UUID.randomUUID());
                version.setTimestamp(8, now);
                assertThat(version.executeUpdate()).isEqualTo(1);
            }
        }
        assertInsufficientPrivilege(
                "UPDATE booking.booking_version SET cargo_summary = '書き換え' WHERE transport_request_id = ?");
        assertInsufficientPrivilege("DELETE FROM booking.booking_version WHERE transport_request_id = ?");
    }

    /**
     * 監査記録は追記専用（#53、Bolt 114）。印の一覧の一致だけでは、一覧と印を一緒に外すと通るので、表を名指しする。
     * 権限は行がなくても調べられるので、行は作らない。
     */
    @Test
    void アプリケーション利用者は監査記録を更新も削除もできない() throws SQLException {
        try (Connection connection = connectAsApplicationUser()) {
            for (String sql : new String[] {
                "UPDATE identity.audit_record SET result = result WHERE false",
                "DELETE FROM identity.audit_record WHERE false"
            }) {
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    assertThatThrownBy(statement::executeUpdate)
                            .isInstanceOfSatisfying(
                                    SQLException.class,
                                    e -> assertThat(e.getSQLState()).isEqualTo(INSUFFICIENT_PRIVILEGE));
                }
            }
        }
    }

    private void assertInsufficientPrivilege(String sql) throws SQLException {
        try (Connection connection = connectAsApplicationUser();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, transportRequestId);
            assertThatThrownBy(statement::executeUpdate)
                    .isInstanceOfSatisfying(
                            SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo(INSUFFICIENT_PRIVILEGE));
        }
    }

    private static Set<String> appendOnlyMarkedTables(Connection connection) throws SQLException {
        return tables(
                connection,
                "SELECT n.nspname || '.' || c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace"
                        + " WHERE c.relkind = 'r' AND obj_description(c.oid, 'pg_class') LIKE '% [append-only]'");
    }

    private static Set<String> noDeleteMarkedTables(Connection connection) throws SQLException {
        return tables(
                connection,
                "SELECT n.nspname || '.' || c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace"
                        + " WHERE c.relkind = 'r' AND obj_description(c.oid, 'pg_class') LIKE '% [no-delete]'");
    }

    private Set<String> tablesWithoutUpdatePrivilege(Connection connection) throws SQLException {
        return tablesWithoutPrivilege(connection, "UPDATE");
    }

    private Set<String> tablesWithoutPrivilege(Connection connection, String privilege) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT table_schema || '.' || table_name"
                + " FROM information_schema.tables WHERE " + APPLICATION_SCHEMAS
                + " AND table_type = 'BASE TABLE'"
                + " AND NOT has_table_privilege(?, table_schema || '.' || table_name, ?)")) {
            statement.setString(1, appUser);
            statement.setString(2, privilege);
            return collect(statement.executeQuery());
        }
    }

    private static Set<String> tables(Connection connection, String sql) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            return collect(statement.executeQuery());
        }
    }

    private static Set<String> collect(ResultSet result) throws SQLException {
        try (result) {
            Set<String> names = new HashSet<>();
            while (result.next()) {
                names.add(result.getString(1));
            }
            return names;
        }
    }
}
