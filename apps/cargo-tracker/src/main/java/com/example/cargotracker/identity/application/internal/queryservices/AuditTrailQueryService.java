package com.example.cargotracker.identity.application.internal.queryservices;

import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.aggregates.Company;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyRepository;
import com.example.cargotracker.identity.domain.model.aggregates.User;
import com.example.cargotracker.identity.domain.model.aggregates.UserRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditSearchCriteria;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 監査証跡を照会する入力ポート（US-17。Bolt 68。CP-68-1・CP-68-3）。監査担当者だけが、すべての企業の記録を照会する（仮。台帳 D-175）。
 * 期間は日本時間の日付で最長 31 日、行は発生時刻の古い順に 200 件まで。照会そのものは記録しない（権限のない試行は認可の拒否で記録する）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code IdentityConfiguration} が担う。
 */
@Service
public class AuditTrailQueryService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
    private static final int MAX_DAYS = 31;
    private static final int LIMIT = 200;

    private final AuditRecordRepository auditRecords;
    private final UserRepository users;
    private final CompanyRepository companies;

    public AuditTrailQueryService(
            AuditRecordRepository auditRecords, UserRepository users, CompanyRepository companies) {
        this.auditRecords = auditRecords;
        this.users = users;
        this.companies = companies;
    }

    @Transactional(readOnly = true)
    public AuditTrailResult search(AuthenticatedActor actor, AuditTrailQuery query) {
        if (!actor.hasRole(Role.AUDITOR)) {
            return new AuditTrailResult.Forbidden();
        }
        Optional<AuditTrailProblem> problem = problemOf(query);
        if (problem.isPresent()) {
            return new AuditTrailResult.Invalid(problem.get());
        }
        List<AuditRecord> found = auditRecords.search(criteriaOf(query), LIMIT + 1);
        List<AuditRecord> shown = found.subList(0, Math.min(found.size(), LIMIT));
        return new AuditTrailResult.Found(named(shown), found.size() > LIMIT, LIMIT);
    }

    private static Optional<AuditTrailProblem> problemOf(AuditTrailQuery query) {
        if (query.to().isBefore(query.from())) {
            return Optional.of(AuditTrailProblem.PERIOD_REVERSED);
        }
        if (ChronoUnit.DAYS.between(query.from(), query.to()) >= MAX_DAYS) {
            return Optional.of(AuditTrailProblem.PERIOD_TOO_LONG);
        }
        if (query.targetType().isEmpty() && !query.targetId().isEmpty()) {
            return Optional.of(AuditTrailProblem.TARGET_TYPE_REQUIRED);
        }
        return Optional.empty();
    }

    private static AuditSearchCriteria criteriaOf(AuditTrailQuery query) {
        return new AuditSearchCriteria(
                startOf(query.from()),
                startOf(query.to().plusDays(1)),
                optional(query.targetType()),
                optional(query.targetId()));
    }

    private static UtcInstant startOf(LocalDate date) {
        return new UtcInstant(date.atStartOfDay(ZONE).toInstant());
    }

    private static Optional<String> optional(String value) {
        return value.isEmpty() ? Optional.empty() : Optional.of(value);
    }

    /** 主体の利用者と企業の今の名前を添える。同じ利用者と企業は一度だけ引く。 */
    private List<AuditTrailEntry> named(List<AuditRecord> records) {
        Map<UserId, Optional<String>> userNames = new HashMap<>();
        Map<CompanyId, Optional<String>> companyNames = new HashMap<>();
        return records.stream()
                .map(each -> new AuditTrailEntry(
                        each,
                        Optional.ofNullable(each.actorUserId())
                                .flatMap(id -> userNames.computeIfAbsent(
                                        id, key -> users.findById(key).map(User::displayName))),
                        Optional.ofNullable(each.actorCompanyId())
                                .flatMap(id -> companyNames.computeIfAbsent(
                                        id, key -> companies.findById(key).map(Company::name)))))
                .toList();
    }
}
