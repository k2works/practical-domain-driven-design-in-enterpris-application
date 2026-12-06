package com.example.cargotracker.identity.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.interfaces.api.BookingParties;
import com.example.cargotracker.booking.interfaces.api.BookingPartyQuery;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeAcceptanceOutcome;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeAcceptanceService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationsQueryService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationsView;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosureScope;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import java.util.Set;
import java.util.UUID;

/**
 * 荷受人の招待の受諾（US-19 AC2。W14 の Bolt 91）のステップ定義。アクセス・監査の入力ポートと照会、予約の公開 API（当事者の照会）だけを
 * 呼ぶ（AT-05）。
 */
public class ConsigneeAcceptanceSteps {

    private static final UserId CONSIGNEE_USER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000091101"));
    private static final CompanyId OTHER_COMPANY =
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000091999"));

    private final ConsigneeAcceptanceService acceptance;
    private final ConsigneeInvitationsQueryService queries;
    private final BookingPartyQuery bookings;
    private final InMemoryAccessGrantRepository grants;
    private final InMemoryAuditRecordRepository auditRecords;
    private ConsigneeAcceptanceOutcome outcome;

    public ConsigneeAcceptanceSteps(
            ConsigneeAcceptanceService acceptance,
            ConsigneeInvitationsQueryService queries,
            BookingPartyQuery bookings,
            InMemoryAccessGrantRepository grants,
            InMemoryAuditRecordRepository auditRecords) {
        this.acceptance = acceptance;
        this.queries = queries;
        this.bookings = bookings;
        this.grants = grants;
        this.auditRecords = auditRecords;
    }

    @もし("荷受人が追跡番号 {string} の予約の招待を受諾する")
    public void 荷受人が受諾する(String trackingNumber) {
        outcome = acceptance.accept(
                actor(consigneeCompany(trackingNumber), Role.CONSIGNEE),
                grant(trackingNumber).id());
    }

    @もし("別の企業の荷受人が追跡番号 {string} の予約の招待を受諾する")
    public void 別の企業の荷受人が受諾する(String trackingNumber) {
        outcome = acceptance.accept(
                actor(OTHER_COMPANY, Role.CONSIGNEE), grant(trackingNumber).id());
    }

    @もし("荷受人の役割でない利用者が追跡番号 {string} の予約の招待を受諾する")
    public void 荷受人でない利用者が受諾する(String trackingNumber) {
        outcome = acceptance.accept(
                actor(consigneeCompany(trackingNumber), Role.SHIPPER),
                grant(trackingNumber).id());
    }

    @ならば("受諾の結果は {string} である")
    public void 受諾の結果(String expected) {
        String actual =
                switch (outcome) {
                    case ConsigneeAcceptanceOutcome.Accepted _ -> "受諾された";
                    case ConsigneeAcceptanceOutcome.AlreadyAccepted _ -> "すでに受諾済み";
                    case ConsigneeAcceptanceOutcome.Expired _ -> "期限切れ";
                    case ConsigneeAcceptanceOutcome.Closed _ -> "無効な招待";
                    case ConsigneeAcceptanceOutcome.NotFound _ -> "招待がない";
                    case ConsigneeAcceptanceOutcome.OutOfScope _ -> "担当範囲の外";
                    case ConsigneeAcceptanceOutcome.Forbidden _ -> "受諾できる役割ではない";
                };
        assertThat(actual).isEqualTo(expected);
    }

    @ならば("追跡番号 {string} の予約の参照許可は {string} である")
    public void 参照許可の状態(String trackingNumber, String expected) {
        assertThat(label(grant(trackingNumber).status())).isEqualTo(expected);
    }

    @ならば("追跡番号 {string} の予約の参照許可に受諾した利用者と時刻が残っている")
    public void 受諾した利用者が残る(String trackingNumber) {
        AccessGrant grant = grant(trackingNumber);
        assertThat(grant.consigneeUserId()).contains(CONSIGNEE_USER);
        assertThat(grant.acceptedAt()).isPresent();
    }

    @ならば("荷受人の招待の受諾が監査記録に {int} 件残っている")
    public void 受諾の監査記録(int count) {
        assertThat(auditRecords.findByActorUserId(CONSIGNEE_USER))
                .filteredOn(audit -> audit.action() == AuditAction.ACCESS_GRANT_ACCEPTED)
                .hasSize(count);
    }

    @ならば("荷受人が追跡番号 {string} の予約の招待を開くと予約の追跡は示されない")
    public void 受諾の前は予約の追跡が示されない(String trackingNumber) {
        ConsigneeInvitationsView view = queries.detail(
                actor(consigneeCompany(trackingNumber), Role.CONSIGNEE),
                grant(trackingNumber).id());
        assertThat(((ConsigneeInvitationsView.Detail) view).tracking()).isEmpty();
    }

    @ならば("荷受人に示す開示範囲は {string} だけである")
    public void 開示範囲(String items) {
        assertThat(DisclosureScope.STANDARD.items()).containsExactly(items.split("、"));
    }

    @ならば("荷受人が追跡番号 {string} の予約の招待を開くと受諾済みとして開ける")
    public void 受諾済みとして開ける(String trackingNumber) {
        ConsigneeInvitationsView view = queries.detail(
                actor(consigneeCompany(trackingNumber), Role.CONSIGNEE),
                grant(trackingNumber).id());
        assertThat(((ConsigneeInvitationsView.Detail) view).grant().status()).isEqualTo(AccessGrantStatus.ACTIVE);
    }

    private AccessGrant grant(String trackingNumber) {
        BookingParties parties = parties(trackingNumber);
        return grants.all(parties.bookingId(), parties.consigneeCompanyId()).getFirst();
    }

    private CompanyId consigneeCompany(String trackingNumber) {
        return parties(trackingNumber).consigneeCompanyId();
    }

    private BookingParties parties(String trackingNumber) {
        return bookings.findByTrackingNumber(trackingNumber).orElseThrow();
    }

    private static String label(AccessGrantStatus status) {
        return switch (status) {
            case INVITED -> "招待中";
            case ACTIVE -> "受諾済み";
            case REVOKED -> "取消し済み";
            case EXPIRED -> "期限切れ";
        };
    }

    private static AuthenticatedActor actor(CompanyId company, Role role) {
        return new AuthenticatedActor(CONSIGNEE_USER, company, Set.of(role), "荷受人 花子", "荷受人株式会社");
    }
}
