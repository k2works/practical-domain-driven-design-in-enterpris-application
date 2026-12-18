package com.example.cargotracker.identity.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.domain.model.valueobjects.AmendmentStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.AccessGrantStatus;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.AuthenticationRejection;
import com.example.cargotracker.identity.domain.model.valueobjects.SuspensionReason;
import com.example.cargotracker.identity.domain.model.valueobjects.UserStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.QuotationStatus;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestStatus;
import com.example.cargotracker.routing.domain.model.valueobjects.RouteVersionStatus;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectionStatus;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneState;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 監査記録に残る理由と状態の値に、画面の名前の漏れがないこと（US-17。Bolt 68-3 の R-1）。業務のコンテキストの状態の列挙に値を足すと
 * 落ちるので、監査証跡の画面の名前をそのときに足す。
 */
class AuditValueNamesTest {

    @Test
    void 業務の状態のすべての値に名前がある() {
        Map<String, Stream<Enum<?>>> states = Map.of(
                "TRANSPORT_REQUEST", Arrays.stream(TransportRequestStatus.values()),
                "QUOTATION", Arrays.stream(QuotationStatus.values()),
                "ROUTING_CASE", Arrays.stream(RouteVersionStatus.values()),
                "BOOKING",
                        Stream.concat(Arrays.stream(BookingStatus.values()), Arrays.stream(AmendmentStatus.values())),
                "TRACKING_RECORD",
                        Stream.concat(Arrays.stream(MilestoneState.values()), Arrays.stream(CorrectionStatus.values())),
                "ACCESS_GRANT", Arrays.stream(AccessGrantStatus.values()));

        states.forEach((type, values) -> values.forEach(value -> assertThat(
                        AuditValueNames.state(AuditAction.ACCESS_GRANT_REVOKED, type, value.name(), Map.of()))
                .as("%s の %s", type, value.name())
                .endsWith("（" + value.name() + "）")));
    }

    /**
     * 業務の操作の版の欄の名前。版でない番号を記録する操作を足したら、ここに足し、{@code AuditValueNames.versionLabel} にも足す。
     * 足し忘れると、版の欄が黙って「版」と誤って表示される（#72 の F-6）。
     */
    private static final Map<BusinessOperation, String> VERSION_LABELS = Map.ofEntries(
            Map.entry(BusinessOperation.TRANSPORT_REQUEST_APPROVED, "版"),
            Map.entry(BusinessOperation.TRANSPORT_REQUEST_SENT_BACK, "版"),
            Map.entry(BusinessOperation.TRANSPORT_REQUEST_REVISED, "版"),
            Map.entry(BusinessOperation.TRANSPORT_REQUEST_WITHDRAWN, "版"),
            Map.entry(BusinessOperation.QUOTATION_PRESENTED, "見積り番号"),
            Map.entry(BusinessOperation.QUOTATION_DECLINED, "見積り番号"),
            Map.entry(BusinessOperation.BOOKING_CONFIRMED, "見積り番号"),
            Map.entry(BusinessOperation.QUOTATION_APPROVED, "経路版"),
            Map.entry(BusinessOperation.ROUTE_CONFIRMED, "経路版"),
            Map.entry(BusinessOperation.BOOKING_CHANGE_REQUESTED, "申請"),
            Map.entry(BusinessOperation.BOOKING_CANCELLATION_REQUESTED, "申請"),
            Map.entry(BusinessOperation.BOOKING_CHANGE_APPROVED, "申請"),
            Map.entry(BusinessOperation.BOOKING_CHANGE_REJECTED, "申請"),
            Map.entry(BusinessOperation.BOOKING_CANCELLATION_APPROVED, "申請"),
            Map.entry(BusinessOperation.BOOKING_CANCELLATION_REJECTED, "申請"),
            Map.entry(BusinessOperation.BOOKING_AMENDMENT_CONFIRMED, "予約版"),
            Map.entry(BusinessOperation.BOOKING_AMENDMENT_CANCELLED, "予約版"),
            Map.entry(BusinessOperation.MILESTONE_REGISTERED, "実績"),
            Map.entry(BusinessOperation.MILESTONE_ADOPTED, "実績"),
            Map.entry(BusinessOperation.CORRECTION_REGISTERED, "訂正"),
            Map.entry(BusinessOperation.CORRECTION_APPROVED, "訂正"),
            Map.entry(BusinessOperation.CORRECTION_DISMISSED, "訂正"));

    @Test
    void 業務の操作のすべての値が監査の操作にあり_版の欄の名前を決めてある() {
        assertThat(VERSION_LABELS.keySet())
                .as("版の欄の名前の表に、業務の操作のすべてを載せる（足し忘れの検出）")
                .containsExactlyInAnyOrder(BusinessOperation.values());

        for (BusinessOperation operation : BusinessOperation.values()) {
            AuditAction action = AuditAction.valueOf(operation.name());
            assertThat(AuditValueNames.versionLabel(action))
                    .as("%s の版の欄の名前", operation)
                    .isEqualTo(VERSION_LABELS.get(operation));
        }
    }

    @Test
    void 認証の拒否と停止の理由のすべての値に名前がある() {
        Stream.concat(Arrays.stream(AuthenticationRejection.values()), Arrays.stream(SuspensionReason.values()))
                .map(Enum::name)
                .forEach(code ->
                        assertThat(AuditValueNames.reason(code)).as(code).endsWith("（" + code + "）"));
    }

    @Test
    void 利用状態と役割のすべての値に名前がある() {
        for (UserStatus status : UserStatus.values()) {
            assertThat(AuditValueNames.state(AuditAction.USER_SUSPENDED, "USER", status.name(), Map.of()))
                    .endsWith("（" + status.name() + "）");
        }
        assertThat(AuditValueNames.state(AuditAction.ROLES_CHANGED, "USER", "", Map.of()))
                .isEqualTo("なし");
    }
}
