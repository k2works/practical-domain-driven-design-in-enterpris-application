package com.example.cargotracker.identity.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.cargotracker.identity.application.internal.commandservices.AuditAccessDenialService;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailEntry;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQuery;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQueryService;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailResult;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.Company;
import com.example.cargotracker.identity.domain.model.aggregates.CompanyRepository;
import com.example.cargotracker.identity.domain.model.aggregates.User;
import com.example.cargotracker.identity.domain.model.aggregates.UserRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditInspection;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditTarget;
import com.example.cargotracker.identity.domain.model.valueobjects.CompanyKind;
import com.example.cargotracker.identity.domain.model.valueobjects.EmailAddress;
import com.example.cargotracker.identity.domain.model.valueobjects.UserStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEvidence;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 監査証跡の照会（US-17。Bolt 68）のステップ定義。identity の入力ポートだけを呼ぶ。 */
public class AuditTrailSteps {

    private static final CompanyId COMPANY = new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000068001"));
    private static final UserId SALES = new UserId(UUID.fromString("00000000-0000-0000-0000-000000068002"));

    private final InMemoryAuditRecordRepository auditRecords;
    private final UserRepository users = mock(UserRepository.class);
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final AuditTrailQueryService queryService;
    private static final UtcInstant INSPECTION_START = new UtcInstant(Instant.parse("2026-12-01T00:00:00Z"));
    private final FakeEvidenceSource evidence = new FakeEvidenceSource();
    private AuditTrailResult lastResult;

    public AuditTrailSteps(InMemoryAuditRecordRepository auditRecords) {
        this.auditRecords = auditRecords;
        this.queryService =
                new AuditTrailQueryService(auditRecords, users, companies, List.of(evidence), INSPECTION_START);
    }

    @前提("監査記録の利用者 {string}（企業 {string}）がいる")
    public void 利用者がいる(String name, String company) {
        given(users.findById(SALES))
                .willReturn(Optional.of(User.of(
                        SALES,
                        COMPANY,
                        EmailAddress.of("sales@example.com"),
                        name,
                        "{noop}x",
                        UserStatus.ACTIVE,
                        Set.of(Role.SALES))));
        given(companies.findById(COMPANY))
                .willReturn(Optional.of(Company.of(COMPANY, company, CompanyKind.OPERATOR, true)));
    }

    @前提("利用者 {string} が {string} に対象の種類 {string}・ID {string} の担当範囲の外の試行をした")
    public void 担当範囲の外の試行(String name, String at, String type, String id) {
        auditRecords.append(AuditRecord.assignedScopeDenied(SALES, COMPANY, type, id, instant(at)));
    }

    @前提("利用者 {string} が {string} にログアウトした")
    public void ログアウトした(String name, String at) {
        auditRecords.append(AuditRecord.logout(SALES, COMPANY, instant(at)));
    }

    @もし("監査担当者が {string} から {string} までの監査証跡を照会する")
    public void 期間で照会する(String from, String to) {
        search(Role.AUDITOR, from, to, "", "");
    }

    @もし("監査担当者が {string} から {string} までの対象の種類 {string}・ID {string} の監査証跡を照会する")
    public void 対象を指定して照会する(String from, String to, String type, String id) {
        search(Role.AUDITOR, from, to, type, id);
    }

    @もし("営業担当者が {string} から {string} までの監査証跡の照会を試みる")
    public void 営業担当者が照会する(String from, String to) {
        search(Role.SALES, from, to, "", "");
    }

    @もし("利用者 {string} の権限のない監査証跡の照会の試行が {string} に記録される")
    public void 試行が記録される(String name, String at) {
        TransactionTemplate immediate = new TransactionTemplate(mock(PlatformTransactionManager.class));
        new AuditAccessDenialService(auditRecords, Clock.fixed(Instant.parse(at), ZoneOffset.UTC), immediate)
                .recordDenied(SALES, COMPANY);
    }

    @ならば("監査証跡は次の順で示される")
    public void 次の順で示される(DataTable table) {
        List<Map<String, String>> expected = table.asMaps();
        assertThat(entries())
                .map(entry -> Map.of(
                        "時刻", entry.auditRecord().occurredAt().instant().toString(),
                        "操作", entry.auditRecord().action().name(),
                        "主体", entry.actorName().orElse("なし"),
                        "企業", entry.companyName().orElse("なし"),
                        "対象",
                                entry.auditRecord().target() == null
                                        ? "なし"
                                        : entry.auditRecord().target().type() + " "
                                                + entry.auditRecord().target().id(),
                        "結果", entry.auditRecord().result().name().equals("SUCCESS") ? "成功" : "失敗"))
                .containsExactlyElementsOf(expected);
    }

    @ならば("監査証跡の操作と対象と版と前後の状態は次のとおりである")
    public void 業務の操作が示される(DataTable table) {
        assertThat(entries())
                .map(entry -> {
                    AuditTarget target = entry.auditRecord().target();
                    return Map.of(
                            "操作", entry.auditRecord().action().name(),
                            "対象", target.type() + " " + target.id(),
                            "版", target.version(),
                            "前", Objects.requireNonNullElse(target.beforeState(), "なし"),
                            "後", target.afterState(),
                            "結果", entry.auditRecord().result().name().equals("SUCCESS") ? "成功" : "失敗");
                })
                .containsExactlyElementsOf(table.asMaps());
    }

    @ならば("監査証跡に本予約の確定が追跡番号を対象に版 {int} の前の状態なしで示される")
    public void 本予約の確定が示される(int version) {
        assertThat(entries()).singleElement().satisfies(entry -> {
            AuditTarget target = entry.auditRecord().target();
            assertThat(entry.auditRecord().action()).isEqualTo(AuditAction.BOOKING_CONFIRMED);
            assertThat(target.type()).isEqualTo("BOOKING");
            assertThat(target.id()).matches("CT[0-9A-Z]{12}");
            assertThat(target.version()).isEqualTo(String.valueOf(version));
            assertThat(target.beforeState()).isNull();
            assertThat(target.afterState()).isEqualTo("CONFIRMED");
        });
    }

    @前提("利用者 {string} が参照許可 {string} を {string} に招待し {string} に受諾した")
    public void 参照許可を招待して受諾した(String name, String grant, String invitedAt, String acceptedAt) {
        auditRecords.append(AuditRecord.accessGrantInvited(SALES, COMPANY, UUID.fromString(grant), instant(invitedAt)));
        auditRecords.append(
                AuditRecord.accessGrantAccepted(SALES, COMPANY, UUID.fromString(grant), instant(acceptedAt)));
    }

    @前提("利用者 {string} が {string} から 1 秒おきに {int} 回ログアウトした")
    public void 繰り返しログアウトした(String name, String from, int count) {
        for (int i = 0; i < count; i++) {
            auditRecords.append(AuditRecord.logout(
                    SALES, COMPANY, new UtcInstant(instant(from).instant().plusSeconds(i))));
        }
    }

    @もし("監査担当者が {string} から {string} までの監査証跡の {int} ページ目を照会する")
    public void ページを指定して照会する(String from, String to, int page) {
        lastResult = queryService.search(
                AuthenticatedActorFixture.auditor(SALES, COMPANY),
                new AuditTrailQuery(LocalDate.parse(from), LocalDate.parse(to), "", "", page));
    }

    @ならば("監査証跡は {int} 件で次のページがある")
    public void 次のページがある(int count) {
        assertThat(entries()).hasSize(count);
        assertThat(((AuditTrailResult.Found) lastResult).hasNext()).isTrue();
    }

    @ならば("監査証跡は {int} 件で次のページがない")
    public void 次のページがない(int count) {
        assertThat(entries()).hasSize(count);
        assertThat(((AuditTrailResult.Found) lastResult).hasNext()).isFalse();
    }

    @前提("経路設計案件 {string} の経路版 {int} が {string} に確定した業務データがある")
    public void 経路の確定の業務データがある(String number, int version, String at) {
        evidence.add(new BusinessOperationEvidence(BusinessOperation.ROUTE_CONFIRMED, number, version, instant(at)));
    }

    @前提("経路設計案件 {string} の経路版 {int} が {string} に確定し監査記録もある")
    public void 経路の確定と監査記録がある(String number, int version, String at) {
        経路の確定の業務データがある(number, version, at);
        auditRecords.append(AuditRecord.businessOperation(
                SALES,
                COMPANY,
                AuditAction.ROUTE_CONFIRMED,
                new AuditTarget("ROUTING_CASE", number, Integer.toString(version), "CANDIDATES_PRESENTED", "CONFIRMED"),
                instant(at)));
    }

    @前提("追跡番号 {string} の本予約の確定と実績 {int} の登録が {string} に行われた業務データがある")
    public void 予約と追跡の業務データがある(String number, int milestoneNo, String at) {
        evidence.add(new BusinessOperationEvidence(BusinessOperation.BOOKING_CONFIRMED, number, 1, instant(at)));
        evidence.add(new BusinessOperationEvidence(
                BusinessOperation.MILESTONE_REGISTERED, number, milestoneNo, instant(at)));
    }

    @ならば("調査が必要な欠落は {string} の本予約の確定と追跡の実績の登録の 2 件である")
    public void 予約と追跡の欠落は2件(String number) {
        assertThat(((AuditTrailResult.Found) lastResult).inspection().gaps())
                .extracting(BusinessOperationEvidence::operation, BusinessOperationEvidence::targetId)
                .containsExactlyInAnyOrder(
                        tuple(BusinessOperation.BOOKING_CONFIRMED, number),
                        tuple(BusinessOperation.MILESTONE_REGISTERED, number));
    }

    @ならば("調査が必要な欠落は {string} の経路版 {int} の経路の確定の 1 件である")
    public void 欠落は1件(String number, int version) {
        AuditInspection inspection = ((AuditTrailResult.Found) lastResult).inspection();
        assertThat(inspection.applicable()).isTrue();
        assertThat(inspection.total()).isEqualTo(1);
        assertThat(inspection.gaps())
                .extracting(
                        BusinessOperationEvidence::operation,
                        BusinessOperationEvidence::targetId,
                        BusinessOperationEvidence::targetVersion)
                .containsExactly(tuple(BusinessOperation.ROUTE_CONFIRMED, number, version));
    }

    @ならば("この期間は欠落の点検の対象外である")
    public void 点検の対象外() {
        assertThat(((AuditTrailResult.Found) lastResult).inspection().applicable())
                .isFalse();
    }

    @ならば("監査証跡は {int} 件である")
    public void 件数(int count) {
        assertThat(entries()).hasSize(count);
    }

    @ならば("監査証跡の照会は権限がないとして何も開示しない")
    public void 何も開示しない() {
        assertThat(lastResult).isEqualTo(new AuditTrailResult.Forbidden());
    }

    private List<AuditTrailEntry> entries() {
        return ((AuditTrailResult.Found) lastResult).entries();
    }

    private void search(Role role, String from, String to, String type, String id) {
        AuthenticatedActor actor = new AuthenticatedActor(SALES, COMPANY, Set.of(role), "担当", "A 社", Set.of());
        lastResult = queryService.search(
                actor, new AuditTrailQuery(LocalDate.parse(from), LocalDate.parse(to), type, id, 1));
    }

    private static UtcInstant instant(String text) {
        return new UtcInstant(Instant.parse(text));
    }
}
