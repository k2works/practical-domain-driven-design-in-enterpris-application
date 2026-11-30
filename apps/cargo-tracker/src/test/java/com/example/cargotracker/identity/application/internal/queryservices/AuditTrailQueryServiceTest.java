package com.example.cargotracker.identity.application.internal.queryservices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.cargotracker.identity.acceptance.InMemoryAuditRecordRepository;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyRepository;
import com.example.cargotracker.identity.domain.model.aggregates.UserRepository;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** 監査証跡の照会の入力の確かめ、期間の端、上限、権限（US-17。Bolt 68。CP-68-1・CP-68-3）。 */
class AuditTrailQueryServiceTest {

    private static final UserId USER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000068101"));
    private static final CompanyId COMPANY = new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000068102"));

    private final InMemoryAuditRecordRepository auditRecords = new InMemoryAuditRecordRepository();
    private final UserRepository users = mock(UserRepository.class);
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final AuditTrailQueryService service = new AuditTrailQueryService(auditRecords, users, companies);

    AuditTrailQueryServiceTest() {
        given(users.findById(any())).willReturn(Optional.empty());
        given(companies.findById(any())).willReturn(Optional.empty());
    }

    private static AuthenticatedActor actor(Role role) {
        return new AuthenticatedActor(USER, COMPANY, Set.of(role), "担当", "A 社", Set.of());
    }

    private AuditTrailResult search(String from, String to, String type, String id) {
        return service.search(
                actor(Role.AUDITOR), new AuditTrailQuery(LocalDate.parse(from), LocalDate.parse(to), type, id));
    }

    private void recordAt(String instant) {
        auditRecords.append(AuditRecord.logout(USER, COMPANY, new UtcInstant(Instant.parse(instant))));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "AUDITOR", mode = EnumSource.Mode.EXCLUDE)
    void 監査担当者でなければ何も返さない(Role role) {
        recordAt("2026-11-01T00:00:00Z");

        assertThat(service.search(
                        actor(role),
                        new AuditTrailQuery(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-01"), "", "")))
                .isEqualTo(new AuditTrailResult.Forbidden());
    }

    @Test
    void 期間は日本時間の開始日の始まりから終了日の終わりまで() {
        recordAt("2026-10-31T14:59:59.999999Z");
        recordAt("2026-10-31T15:00:00Z");
        recordAt("2026-11-01T14:59:59.999999Z");
        recordAt("2026-11-01T15:00:00Z");

        assertThat(search("2026-11-01", "2026-11-01", "", ""))
                .isInstanceOfSatisfying(
                        AuditTrailResult.Found.class,
                        found -> assertThat(found.entries())
                                .extracting(entry -> entry.auditRecord()
                                        .occurredAt()
                                        .instant()
                                        .toString())
                                .containsExactly("2026-10-31T15:00:00Z", "2026-11-01T14:59:59.999999Z"));
    }

    @ParameterizedTest
    @CsvSource({
        "2026-11-02, 2026-11-01, '', '', PERIOD_REVERSED",
        "2026-11-01, 2026-12-02, '', '', PERIOD_TOO_LONG",
        "2026-11-01, 2026-11-01, '', TR-2026-0001, TARGET_TYPE_REQUIRED"
    })
    void 条件の誤りは理由を返す(String from, String to, String type, String id, AuditTrailProblem problem) {
        assertThat(search(from, to, type, id)).isEqualTo(new AuditTrailResult.Invalid(problem));
    }

    @Test
    void 三十一日の期間は照会できる() {
        assertThat(search("2026-11-01", "2026-12-01", "", "")).isInstanceOf(AuditTrailResult.Found.class);
    }

    @ParameterizedTest
    @CsvSource({"200, false", "201, true"})
    void 上限の二百件を超えたら二百件だけ返して超えたことを示す(int count, boolean truncated) {
        for (int i = 0; i < count; i++) {
            recordAt(Instant.parse("2026-11-01T00:00:00Z").plusSeconds(i).toString());
        }

        assertThat(search("2026-11-01", "2026-11-01", "", ""))
                .isInstanceOfSatisfying(AuditTrailResult.Found.class, found -> {
                    assertThat(found.entries()).hasSize(200);
                    assertThat(found.truncated()).isEqualTo(truncated);
                    assertThat(found.limit()).isEqualTo(200);
                });
    }

    @Test
    void 同じ利用者と企業の名前は一回の照会で一度だけ引き行のない主体は名前を空にする() {
        recordAt("2026-11-01T00:00:00Z");
        recordAt("2026-11-01T00:00:01Z");

        assertThat(search("2026-11-01", "2026-11-01", "", ""))
                .isInstanceOfSatisfying(
                        AuditTrailResult.Found.class,
                        found -> assertThat(found.entries()).hasSize(2).allSatisfy(entry -> {
                            assertThat(entry.actorName()).isEmpty();
                            assertThat(entry.companyName()).isEmpty();
                        }));
        verify(users, times(1)).findById(USER);
        verify(companies, times(1)).findById(COMPANY);
    }
}
