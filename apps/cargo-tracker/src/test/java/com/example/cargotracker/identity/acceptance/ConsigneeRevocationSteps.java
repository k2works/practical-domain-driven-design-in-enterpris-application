package com.example.cargotracker.identity.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.interfaces.api.BookingParties;
import com.example.cargotracker.booking.interfaces.api.BookingPartyQuery;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeRevocationOutcome;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeRevocationService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationsQueryService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeInvitationsView;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import io.cucumber.java.Before;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import java.util.Set;
import java.util.UUID;

/**
 * 参照許可の取消し（US-19 AC4。IA-INV-06。W14 の Bolt 92）のステップ定義。アクセス・監査の入力ポートと照会、予約の公開 API（当事者）を呼ぶ（AT-05）。
 */
public class ConsigneeRevocationSteps {

    private static final UserId SHIPPER_USER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000090101"));
    private static final UserId CONSIGNEE_USER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000091101"));
    private static final CompanyId OTHER_COMPANY =
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000090999"));

    private final ConsigneeRevocationService revocation;
    private final ConsigneeInvitationsQueryService queries;
    private final BookingPartyQuery bookings;
    private final InMemoryAccessGrantRepository grants;
    private final InMemoryAuditRecordRepository auditRecords;
    private final RecordingAccessGrantEvents events;
    private ConsigneeRevocationOutcome outcome;

    public ConsigneeRevocationSteps(
            ConsigneeRevocationService revocation,
            ConsigneeInvitationsQueryService queries,
            BookingPartyQuery bookings,
            InMemoryAccessGrantRepository grants,
            InMemoryAuditRecordRepository auditRecords,
            RecordingAccessGrantEvents events) {
        this.revocation = revocation;
        this.queries = queries;
        this.bookings = bookings;
        this.grants = grants;
        this.auditRecords = auditRecords;
        this.events = events;
    }

    @Before
    public void イベントの記録を空にする() {
        events.clear();
    }

    @もし("荷主担当者が追跡番号 {string} の予約の招待を取り消す")
    public void 荷主担当者が取り消す(String trackingNumber) {
        outcome = revocation.revoke(
                shipper(parties(trackingNumber).shipperCompanyId(), Role.SHIPPER),
                trackingNumber,
                grant(trackingNumber).id());
    }

    @もし("他社の荷主担当者が追跡番号 {string} の予約の招待を取り消す")
    public void 他社の荷主担当者が取り消す(String trackingNumber) {
        outcome = revocation.revoke(
                shipper(OTHER_COMPANY, Role.SHIPPER),
                trackingNumber,
                grant(trackingNumber).id());
    }

    @もし("営業担当者が追跡番号 {string} の予約の招待を取り消す")
    public void 営業担当者が取り消す(String trackingNumber) {
        outcome = revocation.revoke(
                shipper(parties(trackingNumber).shipperCompanyId(), Role.SALES),
                trackingNumber,
                grant(trackingNumber).id());
    }

    @ならば("取消しの結果は {string} である")
    public void 取消しの結果(String expected) {
        String actual =
                switch (outcome) {
                    case ConsigneeRevocationOutcome.Revoked _ -> "取り消した";
                    case ConsigneeRevocationOutcome.AlreadyClosed _ -> "すでに閉じている";
                    case ConsigneeRevocationOutcome.NotFound _ -> "許可がない";
                    case ConsigneeRevocationOutcome.OutOfScopeBooking _, ConsigneeRevocationOutcome.OutOfScopeGrant _ ->
                        "担当範囲の外";
                    case ConsigneeRevocationOutcome.Forbidden _ -> "取り消せる役割ではない";
                };
        assertThat(actual).isEqualTo(expected);
    }

    @ならば("荷主担当者の参照許可の取消しが監査記録に {int} 件残っている")
    public void 取消しの監査記録(int count) {
        assertThat(auditRecords.findByActorUserId(SHIPPER_USER))
                .filteredOn(audit -> audit.action() == AuditAction.ACCESS_GRANT_REVOKED)
                .hasSize(count);
    }

    @ならば("参照許可の取消しのイベントが {int} 件発行されている")
    public void 取消しのイベント(int count) {
        assertThat(events.count()).isEqualTo(count);
    }

    @ならば("荷受人が追跡番号 {string} の予約の招待を開くと予約の追跡は示されず取り消された状態である")
    public void 取消しの後は追跡が示されない(String trackingNumber) {
        ConsigneeInvitationsView view = queries.detail(
                consignee(parties(trackingNumber).consigneeCompanyId()),
                grant(trackingNumber).id());
        ConsigneeInvitationsView.Detail detail = (ConsigneeInvitationsView.Detail) view;
        assertThat(detail.grant().status()).isEqualTo(AccessGrantStatus.REVOKED);
        assertThat(detail.tracking()).isEmpty();
    }

    @ならば("荷受人の招待の一覧に追跡番号 {string} の予約の招待は出ない")
    public void 一覧に出ない(String trackingNumber) {
        ConsigneeInvitationsView view =
                queries.list(consignee(parties(trackingNumber).consigneeCompanyId()));
        assertThat(((ConsigneeInvitationsView.Listing) view).grants())
                .extracting(AccessGrant::id)
                .doesNotContain(grant(trackingNumber).id());
    }

    private AccessGrant grant(String trackingNumber) {
        BookingParties parties = parties(trackingNumber);
        return grants.all(parties.bookingId(), parties.consigneeCompanyId()).getFirst();
    }

    private BookingParties parties(String trackingNumber) {
        return bookings.findByTrackingNumber(trackingNumber).orElseThrow();
    }

    private static AuthenticatedActor shipper(CompanyId company, Role role) {
        return new AuthenticatedActor(SHIPPER_USER, company, Set.of(role), "荷主 太郎", "荷主株式会社");
    }

    private static AuthenticatedActor consignee(CompanyId company) {
        return new AuthenticatedActor(CONSIGNEE_USER, company, Set.of(Role.CONSIGNEE), "荷受人 花子", "荷受人株式会社");
    }
}
