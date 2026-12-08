package com.example.cargotracker.identity.application.internal.queryservices;

import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordSearch;
import com.example.cargotracker.identity.domain.model.aggregates.Company;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyRepository;
import com.example.cargotracker.identity.domain.model.aggregates.User;
import com.example.cargotracker.identity.domain.model.aggregates.UserRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditSearchCriteria;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditTarget;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 監査証跡を照会する入力ポート（US-17。Bolt 68。CP-68-1・CP-68-3）。監査担当者だけが、すべての企業の記録を照会する（仮。台帳 D-175）。
 * 期間は日本時間の日付で最長 31 日、行は発生時刻の古い順に 1 ページ 200 件。照会そのものは記録しない（権限のない試行は認可の拒否で記録する）。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code IdentityConfiguration} が担う。
 */
@Service
public class AuditTrailQueryService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
    private static final int MAX_DAYS = 31;
    private static final int LIMIT = 200;

    private final AuditRecordSearch auditRecords;
    private final UserRepository users;
    private final CompanyRepository companies;

    public AuditTrailQueryService(AuditRecordSearch auditRecords, UserRepository users, CompanyRepository companies) {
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
        int offset = (query.page() - 1) * LIMIT;
        List<AuditRecord> found = auditRecords.search(criteriaOf(query), offset, LIMIT + 1);
        List<AuditRecord> shown = found.subList(0, Math.min(found.size(), LIMIT));
        return new AuditTrailResult.Found(named(shown), query.page(), found.size() > LIMIT, LIMIT);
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
        // 飛ばす件数が整数に収まらないページは受け付けない
        if (query.page() < 1 || query.page() > Integer.MAX_VALUE / LIMIT) {
            return Optional.of(AuditTrailProblem.PAGE_OUT_OF_RANGE);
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

    /** 主体・対象の利用者と企業、担当企業の変更が指す企業の、今の名前を添える。同じ利用者と企業は一度だけ引く。 */
    private List<AuditTrailEntry> named(List<AuditRecord> records) {
        Map<UserId, Optional<String>> userNames = new HashMap<>();
        Map<CompanyId, Optional<String>> companyNames = new HashMap<>();
        Function<UserId, Optional<String>> userName =
                id -> userNames.computeIfAbsent(id, key -> users.findById(key).map(User::displayName));
        Function<CompanyId, Optional<String>> companyName = id ->
                companyNames.computeIfAbsent(id, key -> companies.findById(key).map(Company::name));
        return records.stream()
                .map(each -> new AuditTrailEntry(
                        each,
                        Optional.ofNullable(each.actorUserId()).flatMap(userName),
                        Optional.ofNullable(each.actorCompanyId()).flatMap(companyName),
                        targetName(each.target(), userName, companyName),
                        referencedCompanies(each, companyName)))
                .toList();
    }

    private static Optional<String> targetName(
            AuditTarget target,
            Function<UserId, Optional<String>> userName,
            Function<CompanyId, Optional<String>> companyName) {
        if (target == null) {
            return Optional.empty();
        }
        return switch (target.type()) {
            case "USER" -> uuid(target.id()).map(UserId::new).flatMap(userName);
            case "COMPANY" -> uuid(target.id()).map(CompanyId::new).flatMap(companyName);
            default -> Optional.empty();
        };
    }

    private static Map<String, String> referencedCompanies(
            AuditRecord auditRecord, Function<CompanyId, Optional<String>> companyName) {
        if (auditRecord.action() != AuditAction.ASSIGNMENTS_CHANGED) {
            return Map.of();
        }
        AuditTarget target = auditRecord.target();
        Map<String, String> names = new HashMap<>();
        Stream.of(target.beforeState(), target.afterState())
                .filter(Objects::nonNull)
                .flatMap(ids -> Arrays.stream(ids.split(",")))
                .forEach(
                        id -> uuid(id).map(CompanyId::new).flatMap(companyName).ifPresent(name -> names.put(id, name)));
        return names;
    }

    /** 対象の ID は文字列で記録するので、UUID でなければ名前を引かない。 */
    private static Optional<UUID> uuid(String text) {
        try {
            return Optional.of(UUID.fromString(text));
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }
}
