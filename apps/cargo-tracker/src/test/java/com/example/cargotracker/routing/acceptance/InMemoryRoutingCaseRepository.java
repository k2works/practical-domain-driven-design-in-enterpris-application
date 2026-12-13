package com.example.cargotracker.routing.acceptance;

import com.example.cargotracker.routing.domain.model.aggregates.ConcurrentRoutingCaseUpdateException;
import com.example.cargotracker.routing.domain.model.aggregates.DuplicateRoutingCaseException;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCase;
import com.example.cargotracker.routing.domain.model.aggregates.RoutingCaseRepository;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteVersionStatus;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseNumber;
import com.example.cargotracker.routing.domain.model.valueobjects.RoutingCaseSummary;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 業務ルール層の受入シナリオと単体テストで使う、メモリ上の経路設計案件のリポジトリ。本物と同じ規則で振る舞う。
 * <ul>
 *   <li>同じ輸送要求版の案件を 2 回保存すると失敗する（UK。R-INV-10）
 *   <li>読み出すたびに保存した時点の写しを返し、更新は読み込んだときの集約の版で照合する（楽観ロック）
 * </ul>
 */
public class InMemoryRoutingCaseRepository implements RoutingCaseRepository {

    private final Map<RoutingCaseNumber, RoutingCase> store = new ConcurrentHashMap<>();

    @Override
    public synchronized void save(RoutingCase routingCase) {
        if (existsForTransportRequestVersion(
                routingCase.transportRequestId(), routingCase.transportRequestVersionNo())) {
            throw new DuplicateRoutingCaseException(
                    routingCase.transportRequestId(), routingCase.transportRequestVersionNo());
        }
        store.put(routingCase.number(), snapshot(routingCase, routingCase.aggregateVersion()));
    }

    @Override
    public synchronized void update(RoutingCase routingCase, UUID operatorId) {
        Objects.requireNonNull(operatorId, "operatorId");
        write(routingCase);
    }

    @Override
    public synchronized void updateBySystem(RoutingCase routingCase) {
        write(routingCase);
    }

    private void write(RoutingCase routingCase) {
        RoutingCase stored = store.get(routingCase.number());
        if (stored == null || stored.aggregateVersion() != routingCase.aggregateVersion()) {
            throw new ConcurrentRoutingCaseUpdateException(routingCase.number(), routingCase.aggregateVersion());
        }
        store.put(routingCase.number(), snapshot(routingCase, routingCase.aggregateVersion() + 1));
    }

    @Override
    public Optional<RoutingCase> findByNumber(RoutingCaseNumber number) {
        return Optional.ofNullable(store.get(number)).map(found -> snapshot(found, found.aggregateVersion()));
    }

    /** メモリ上では押さえるものがないので、案件番号で探すのと同じ（Bolt 37e2）。 */
    @Override
    public Optional<RoutingCase> findByNumberForRouteAssignment(RoutingCaseNumber number) {
        return findByNumber(number);
    }

    @Override
    public List<RoutingCaseNumber> findCaseNumbersConfirmedOnVoyage(String voyageNumber) {
        return store.values().stream()
                .filter(found -> found.routeVersion().status() == RouteVersionStatus.CONFIRMED)
                .filter(found -> found.confirmedVoyageNumbers().contains(voyageNumber))
                .map(RoutingCase::number)
                .sorted(Comparator.comparing(RoutingCaseNumber::text))
                .toList();
    }

    @Override
    public boolean existsForTransportRequestVersion(UUID transportRequestId, int transportRequestVersionNo) {
        return store.values().stream()
                .anyMatch(stored -> stored.transportRequestId().equals(transportRequestId)
                        && stored.transportRequestVersionNo() == transportRequestVersionNo);
    }

    @Override
    public List<RoutingCaseSummary> findSummaries(Set<CompanyId> shipperCompanyIds, int offset, int limit) {
        return store.values().stream()
                .filter(found -> shipperCompanyIds.contains(found.shipperCompanyId()))
                .sorted(Comparator.comparing((RoutingCase found) -> found.quotationExpiresAt()
                                .map(UtcInstant::instant)
                                .orElse(Instant.MAX))
                        .thenComparing(found -> found.requestedAt().instant())
                        .thenComparing(found -> found.number().text()))
                .skip(offset)
                .limit(limit)
                .map(found -> new RoutingCaseSummary(
                        found.number(),
                        found.transportRequestNumber(),
                        found.transportRequestVersionNo(),
                        found.specification().origin(),
                        found.specification().destination(),
                        found.specification().arrivalDeadline(),
                        found.requestedAt(),
                        found.routeVersion().status(),
                        found.quotationExpiresAt().orElse(null)))
                .toList();
    }

    @Override
    public int countSummaries(Set<CompanyId> shipperCompanyIds) {
        return (int) store.values().stream()
                .filter(found -> shipperCompanyIds.contains(found.shipperCompanyId()))
                .count();
    }

    /** 保存した案件の数。 */
    public int count() {
        return store.size();
    }

    public void clear() {
        store.clear();
    }

    private static RoutingCase snapshot(RoutingCase source, long version) {
        return RoutingCase.reconstitute(
                source.id(),
                source.number(),
                source.transportRequestId(),
                source.transportRequestNumber(),
                source.transportRequestVersionNo(),
                source.quotationId(),
                source.routePolicyVia(),
                source.specification(),
                source.requestedAt(),
                source.quotationExpiresAt().orElse(null),
                source.requestedBy().orElse(null),
                source.shipperCompanyId(),
                source.routeVersions(),
                version);
    }
}
