package com.example.cargotracker.identity.infrastructure.persistence;

import com.example.cargotracker.identity.domain.model.aggregates.DuplicateEmailException;
import com.example.cargotracker.identity.domain.model.aggregates.UnreadableUserRecordException;
import com.example.cargotracker.identity.domain.model.aggregates.User;
import com.example.cargotracker.identity.domain.model.aggregates.UserRepository;
import com.example.cargotracker.identity.domain.model.rules.RoleAssignmentPolicy;
import com.example.cargotracker.identity.domain.model.valueobjects.CompanyKind;
import com.example.cargotracker.identity.domain.model.valueobjects.EmailAddress;
import com.example.cargotracker.identity.domain.model.valueobjects.UserDetail;
import com.example.cargotracker.identity.domain.model.valueobjects.UserStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.UserSummary;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

/**
 * 利用者のリポジトリの MyBatis 実装。役割は `user_role` に 1 行ずつ置く。
 */
@Repository
public class MyBatisUserRepository implements UserRepository {

    private final IdentityMapper mapper;
    private final Clock clock;

    public MyBatisUserRepository(IdentityMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public void add(User user) {
        OffsetDateTime now = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
        insertUser(user, now);
        user.roles().stream()
                .sorted()
                .forEach(role -> mapper.insertUserRole(user.id().value(), role.name(), now));
    }

    @Override
    public void addRegistered(User user, UserId grantedBy, UtcInstant at) {
        OffsetDateTime now = at.instant().atOffset(ZoneOffset.UTC);
        insertUser(user, now);
        user.roles().stream()
                .sorted()
                .forEach(role -> mapper.insertGrantedUserRole(user.id().value(), role.name(), grantedBy.value(), now));
    }

    private void insertUser(User user, OffsetDateTime now) {
        try {
            mapper.insertUser(
                    new UserRow(
                            user.id().value(),
                            user.companyId().value(),
                            user.email().value(),
                            user.displayName(),
                            user.passwordHash(),
                            user.status().name(),
                            user.version()),
                    now);
        } catch (DuplicateKeyException e) {
            throw new DuplicateEmailException("同じメールアドレスの利用者が既にある", e);
        }
    }

    @Override
    public Optional<User> findByEmail(EmailAddress email) {
        return mapper.selectUserByEmail(email.value()).map(this::toAggregate);
    }

    @Override
    public boolean changePassword(User user) {
        OffsetDateTime now = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
        return mapper.updateUserPassword(user.id().value(), user.passwordHash(), now) == 1;
    }

    @Override
    public boolean changeRoles(User changed, long expectedVersion, UserId grantedBy, UtcInstant at) {
        OffsetDateTime now = at.instant().atOffset(ZoneOffset.UTC);
        if (mapper.updateUserVersion(changed.id().value(), expectedVersion, now) != 1) {
            return false;
        }
        Set<String> current = Set.copyOf(mapper.selectUserRoles(changed.id().value()));
        Set<String> next = changed.roles().stream().map(Role::name).collect(Collectors.toSet());
        current.stream()
                .filter(role -> !next.contains(role))
                .sorted()
                .forEach(role -> mapper.deleteUserRole(changed.id().value(), role));
        next.stream()
                .filter(role -> !current.contains(role))
                .sorted()
                .forEach(role -> mapper.insertGrantedUserRole(changed.id().value(), role, grantedBy.value(), now));
        return true;
    }

    @Override
    public boolean changeStatus(User changed, long expectedVersion, UtcInstant at) {
        OffsetDateTime now = at.instant().atOffset(ZoneOffset.UTC);
        return mapper.updateUserStatus(changed.id().value(), changed.status().name(), expectedVersion, now) == 1;
    }

    /**
     * 一覧の行を利用者ごとに束ねる。担当企業は担当範囲のある役割のときだけ `COMPANY` の行から集め（管理範囲は数えない。Bolt 38e の決定 (9)）、
     * 役割の行で重ねない。操作者の管理範囲の企業は名前（SQL の企業名の順）、範囲の外は数だけにする（決定 (11)。Bolt 38h）。
     */
    private static List<UserSummary> summaries(List<UserAdministrationRow> found, Set<UUID> scope) {
        return group(found).stream()
                .map(rows -> {
                    UserAdministrationRow first = rows.getFirst();
                    Set<Role> roles =
                            roles(rows.stream().map(UserAdministrationRow::role).toList());
                    boolean assignmentScoped = RoleAssignmentPolicy.holdsAssignmentScopedRole(roles);
                    Map<Boolean, List<String>> byScope =
                            assignmentScoped ? partitionByScope(assignedCompanies(rows), scope) : Map.of();
                    return new UserSummary(
                            new UserId(first.id()),
                            first.companyName(),
                            first.displayName(),
                            new EmailAddress(first.email()),
                            UserStatus.valueOf(first.status()),
                            roles,
                            assignmentScoped,
                            byScope.getOrDefault(true, List.of()),
                            byScope.getOrDefault(false, List.of()).size());
                })
                .toList();
    }

    /** 担当企業の名前を、操作者の管理範囲の中（true）と外（false）に 1 度の走査で分ける。並びは行の順のまま。 */
    private static Map<Boolean, List<String>> partitionByScope(Map<UUID, String> assigned, Set<UUID> scope) {
        return assigned.entrySet().stream()
                .collect(Collectors.partitioningBy(
                        company -> scope.contains(company.getKey()),
                        Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
    }

    /** 利用者の行の `COMPANY` の行を、企業ごとに 1 つ（行の順）にする。役割の数だけ同じ企業が出るので重ねない。 */
    private static Map<UUID, String> assignedCompanies(List<UserAdministrationRow> rows) {
        Map<UUID, String> companies = new LinkedHashMap<>();
        rows.stream()
                .filter(row -> row.assignedCompanyId() != null)
                .forEach(row -> companies.putIfAbsent(row.assignedCompanyId(), row.assignedCompanyName()));
        return companies;
    }

    @Override
    public List<UserSummary> findSummariesIn(Set<CompanyId> companies) {
        if (companies.isEmpty()) {
            return List.of();
        }
        List<UUID> scope = companies.stream().map(CompanyId::value).toList();
        return summaries(mapper.selectUserAdministrationRowsIn(scope), Set.copyOf(scope));
    }

    @Override
    public Optional<UserDetail> findDetail(UserId id) {
        List<UserDetailRow> rows = mapper.selectUserDetailRowsById(id.value());
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        UserDetailRow first = rows.getFirst();
        return Optional.of(new UserDetail(
                new UserId(first.id()),
                new CompanyId(first.companyId()),
                first.companyName(),
                CompanyKind.valueOf(first.companyKind()),
                first.displayName(),
                new EmailAddress(first.email()),
                UserStatus.valueOf(first.status()),
                roles(rows.stream().map(UserDetailRow::role).toList()),
                first.version(),
                Optional.ofNullable(first.lockedUntil()).map(at -> new UtcInstant(at.toInstant())),
                Optional.ofNullable(first.totpEnrolledAt()).map(at -> new UtcInstant(at.toInstant()))));
    }

    /** SQL の並びを保ったまま、利用者ごとの行にまとめる。 */
    private static List<List<UserAdministrationRow>> group(List<UserAdministrationRow> rows) {
        Map<UUID, List<UserAdministrationRow>> byUser = new LinkedHashMap<>();
        rows.forEach(
                row -> byUser.computeIfAbsent(row.id(), id -> new ArrayList<>()).add(row));
        return List.copyOf(byUser.values());
    }

    /** 行の役割の名前（役割のない利用者の行は null）を役割にする。 */
    private static Set<Role> roles(List<String> names) {
        return names.stream().filter(Objects::nonNull).map(Role::valueOf).collect(Collectors.toSet());
    }

    @Override
    public Optional<User> findById(UserId id) {
        return mapper.selectUserById(id.value()).map(this::toAggregate);
    }

    private User toAggregate(UserRow row) {
        List<String> roleNames = mapper.selectUserRoles(row.id());
        try {
            return User.of(
                    new UserId(row.id()),
                    new CompanyId(row.companyId()),
                    new EmailAddress(row.email()),
                    row.displayName(),
                    row.passwordHash(),
                    UserStatus.valueOf(row.status()),
                    roleNames.stream().map(Role::valueOf).collect(Collectors.toSet()),
                    row.version());
        } catch (IllegalArgumentException e) {
            // 行が利用者の不変条件に合わない（役割 0 件・知らない名前など）。DB の誤りは包まない（#53）
            throw new UnreadableUserRecordException(new UserId(row.id()), e);
        }
    }
}
