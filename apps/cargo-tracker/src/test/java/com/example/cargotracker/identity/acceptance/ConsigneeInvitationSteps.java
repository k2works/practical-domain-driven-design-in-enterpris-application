package com.example.cargotracker.identity.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.interfaces.api.BookingParties;
import com.example.cargotracker.booking.interfaces.api.BookingPartyQuery;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeInvitationOutcome;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeInvitationService;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 荷受人の招待（US-19 AC1・AC3・AC5・AC6。W14 の Bolt 90）のステップ定義。アクセス・監査の入力ポートと、予約の公開 API（当事者の照会）だけを
 * 呼ぶ（AT-05）。荷主・荷受人の企業は、予約の公開 API から引く。
 */
public class ConsigneeInvitationSteps {

    private static final UserId SHIPPER_USER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000090101"));
    private static final CompanyId OTHER_COMPANY =
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000090999"));
    private static final CompanyId NOT_CONSIGNEE_COMPANY =
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000090888"));

    private final ConsigneeInvitationService service;
    private final BookingPartyQuery bookings;
    private final InMemoryAccessGrantRepository grants;
    private final InMemoryAuditRecordRepository auditRecords;
    private ConsigneeInvitationOutcome outcome;

    public ConsigneeInvitationSteps(
            ConsigneeInvitationService service,
            BookingPartyQuery bookings,
            InMemoryAccessGrantRepository grants,
            InMemoryAuditRecordRepository auditRecords) {
        this.service = service;
        this.bookings = bookings;
        this.grants = grants;
        this.auditRecords = auditRecords;
    }

    @前提("追跡番号 {string} の予約の荷受人企業に登録済みの利用者がいる")
    public void 荷受人企業に利用者がいる(String trackingNumber) {
        grants.registerUserIn(parties(trackingNumber).consigneeCompanyId());
    }

    @もし("荷主担当者が追跡番号 {string} の予約の荷受人を招待する")
    public void 荷主担当者が荷受人を招待する(String trackingNumber) {
        BookingParties parties = parties(trackingNumber);
        outcome = service.invite(
                actor(parties.shipperCompanyId(), Role.SHIPPER),
                trackingNumber,
                parties.consigneeCompanyId().value());
    }

    @もし("荷主担当者が追跡番号 {string} の予約の荷受人でない企業を指定して招待する")
    public void 荷受人でない企業を指定して招待する(String trackingNumber) {
        BookingParties parties = parties(trackingNumber);
        grants.registerUserIn(NOT_CONSIGNEE_COMPANY);
        outcome = service.invite(
                actor(parties.shipperCompanyId(), Role.SHIPPER), trackingNumber, NOT_CONSIGNEE_COMPANY.value());
    }

    @もし("他社の荷主担当者が追跡番号 {string} の予約の荷受人を招待する")
    public void 他社の荷主担当者が招待する(String trackingNumber) {
        outcome = service.invite(
                actor(OTHER_COMPANY, Role.SHIPPER),
                trackingNumber,
                parties(trackingNumber).consigneeCompanyId().value());
    }

    @もし("営業担当者が追跡番号 {string} の予約の荷受人を招待する")
    public void 営業担当者が招待する(String trackingNumber) {
        BookingParties parties = parties(trackingNumber);
        outcome = service.invite(
                actor(parties.shipperCompanyId(), Role.SALES),
                trackingNumber,
                parties.consigneeCompanyId().value());
    }

    @ならば("招待の結果は {string} である")
    public void 招待の結果(String expected) {
        String actual =
                switch (outcome) {
                    case ConsigneeInvitationOutcome.Invited _ -> "発行された";
                    case ConsigneeInvitationOutcome.AlreadyInvited _ -> "すでに招待がある";
                    case ConsigneeInvitationOutcome.NotConsignee _ -> "予約の荷受人ではない";
                    case ConsigneeInvitationOutcome.NoRegisteredUser _ -> "荷受人企業に利用者がいない";
                    case ConsigneeInvitationOutcome.OutOfScope _ -> "担当範囲の外";
                    case ConsigneeInvitationOutcome.Forbidden _ -> "招待できる役割ではない";
                    case ConsigneeInvitationOutcome.NotFound _ -> "予約がない";
                };
        assertThat(actual).isEqualTo(expected);
    }

    @ならば("追跡番号 {string} の予約の荷受人への参照許可は {int} 件である")
    public void 参照許可の件数(String trackingNumber, int count) {
        assertThat(all(trackingNumber)).hasSize(count);
    }

    @ならば("追跡番号 {string} の予約の荷受人への有効な参照許可は {string} で有効期限は {string} である")
    public void 有効な参照許可の状態と期限(String trackingNumber, String status, String validUntil) {
        AccessGrant open = all(trackingNumber).stream()
                .filter(grant -> grant.status().isOpen())
                .findFirst()
                .orElseThrow();
        assertThat(label(open.status())).isEqualTo(status);
        assertThat(open.validUntil().instant()).isEqualTo(Instant.parse(validUntil));
    }

    @ならば("追跡番号 {string} の予約の荷受人への古い参照許可は期限切れである")
    public void 古い参照許可は期限切れ(String trackingNumber) {
        assertThat(all(trackingNumber)).extracting(AccessGrant::status).contains(AccessGrantStatus.EXPIRED);
    }

    @ならば("荷主担当者の荷受人の招待が監査記録に {int} 件残っている")
    public void 招待の監査記録(int count) {
        assertThat(auditRecords.findByActorUserId(SHIPPER_USER))
                .filteredOn(record -> record.action() == AuditAction.ACCESS_GRANT_INVITED)
                .hasSize(count);
    }

    private List<AccessGrant> all(String trackingNumber) {
        BookingParties parties = parties(trackingNumber);
        return grants.all(parties.bookingId(), parties.consigneeCompanyId());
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
        return new AuthenticatedActor(SHIPPER_USER, company, java.util.Set.of(role), "荷主 太郎", "荷主株式会社");
    }
}
