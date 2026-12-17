package com.example.cargotracker.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.TestcontainersConfiguration;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordSearch;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditSearchCriteria;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/** 監査記録の検索を PostgreSQL で確かめる（US-17。Bolt 68）。ほかのテストの記録と重ならないよう、2091 年の時刻を使い、終わったら戻す。 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AuditRecordSearchIntegrationTest {

    private static final UserId USER = new UserId(UUID.randomUUID());
    private static final CompanyId COMPANY = new CompanyId(UUID.randomUUID());

    @Autowired
    AuditRecordRepository auditRecords;

    @Autowired
    AuditRecordSearch recordSearch;

    private static UtcInstant at(String text) {
        return new UtcInstant(Instant.parse(text));
    }

    private AuditRecord denied(String time, String type, String id) {
        AuditRecord denied = AuditRecord.assignedScopeDenied(USER, COMPANY, type, id, at(time));
        auditRecords.append(denied);
        return denied;
    }

    private List<AuditRecord> search(Optional<String> type, Optional<String> id, int limit) {
        return recordSearch.search(
                new AuditSearchCriteria(at("2091-01-01T00:00:00Z"), at("2091-01-02T00:00:00Z"), type, id), 0, limit);
    }

    @Test
    void 期間は始まりを含み終わりを含まず発生時刻の古い順に返す() {
        denied("2090-12-31T23:59:59.999999Z", "BOOKING", "before");
        AuditRecord last = denied("2091-01-01T23:59:59.999999Z", "BOOKING", "last");
        AuditRecord first = denied("2091-01-01T00:00:00Z", "BOOKING", "first");
        denied("2091-01-02T00:00:00Z", "BOOKING", "after");

        assertThat(search(Optional.empty(), Optional.empty(), 10))
                .extracting(AuditRecord::id)
                .containsExactly(first.id(), last.id());
    }

    @Test
    void 対象の種類とIDで絞り種類を指定しなければ対象のない記録も返す() {
        AuditRecord booking = denied("2091-01-01T01:00:00Z", "BOOKING", "CT1");
        AuditRecord other = denied("2091-01-01T02:00:00Z", "BOOKING", "CT2");
        AuditRecord quotation = denied("2091-01-01T03:00:00Z", "QUOTATION", "CT1");
        AuditRecord logout = AuditRecord.logout(USER, COMPANY, at("2091-01-01T04:00:00Z"));
        auditRecords.append(logout);

        assertThat(search(Optional.empty(), Optional.empty(), 10))
                .extracting(AuditRecord::id)
                .containsExactly(booking.id(), other.id(), quotation.id(), logout.id());
        assertThat(search(Optional.of("BOOKING"), Optional.empty(), 10))
                .extracting(AuditRecord::id)
                .containsExactly(booking.id(), other.id());
        assertThat(search(Optional.of("BOOKING"), Optional.of("CT1"), 10))
                .extracting(AuditRecord::id)
                .containsExactly(booking.id());
    }

    @Test
    void 上限までを古い方から返し保存した項目を復元する() {
        AuditRecord denial = AuditRecord.auditAccessDenied(USER, COMPANY, at("2091-01-01T01:00:00Z"));
        auditRecords.append(denial);
        denied("2091-01-01T02:00:00Z", "BOOKING", "CT1");

        assertThat(search(Optional.empty(), Optional.empty(), 1))
                .singleElement()
                .satisfies(found -> {
                    assertThat(found.action()).isEqualTo(AuditAction.AUDIT_ACCESS_DENIED);
                    assertThat(found.reason()).isEqualTo("NOT_AUDITOR");
                    assertThat(found.target()).isEqualTo(denial.target());
                    assertThat(found.actorUserId()).isEqualTo(USER);
                    assertThat(found.occurredAt()).isEqualTo(denial.occurredAt());
                });
    }

    @Test
    void 飛ばした件数の後から同じ時刻はIDの順で重なりも抜けもなく返す() {
        List<UUID> appended = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            appended.add(denied("2091-01-01T01:00:00Z", "BOOKING", "same-" + i).id());
        }
        AuditSearchCriteria criteria = new AuditSearchCriteria(
                at("2091-01-01T00:00:00Z"), at("2091-01-02T00:00:00Z"), Optional.empty(), Optional.empty());

        List<UUID> paged = Stream.of(0, 2, 4)
                .flatMap(offset -> recordSearch.search(criteria, offset, 2).stream())
                .map(AuditRecord::id)
                .toList();

        assertThat(paged).containsExactlyInAnyOrderElementsOf(appended).doesNotHaveDuplicates();
        assertThat(paged)
                .containsExactlyElementsOf(recordSearch.search(criteria, 0, 10).stream()
                        .map(AuditRecord::id)
                        .toList());
        assertThat(recordSearch.search(criteria, 5, 2)).isEmpty();
    }
}
