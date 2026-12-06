package com.example.cargotracker.identity.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.interfaces.api.BookingParties;
import com.example.cargotracker.booking.interfaces.api.BookingPartyQuery;
import com.example.cargotracker.identity.application.internal.commandservices.ConsigneeAcceptanceService;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryResult;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryResult.Attempt;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryService;
import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 荷受人の追跡の照会（US-10。W14 の Bolt 93）のステップ定義。アクセス・監査の入力ポートと照会、予約の公開 API（当事者の照会）だけを呼ぶ
 * （AT-05）。範囲外の試行の監査記録の書込みは画面の部品が行うので、ここでは記録する対象だけを確かめる。
 */
public class ConsigneeTrackingInquirySteps {

    private static final UserId CONSIGNEE_USER = new UserId(UUID.fromString("00000000-0000-0000-0000-000000091101"));
    private static final CompanyId OTHER_COMPANY =
            new CompanyId(UUID.fromString("00000000-0000-0000-0000-000000093999"));

    private final ConsigneeTrackingInquiryService inquiry;
    private final ConsigneeAcceptanceService acceptance;
    private final BookingPartyQuery bookings;
    private final InMemoryAccessGrantRepository grants;
    private ConsigneeTrackingInquiryResult result;

    public ConsigneeTrackingInquirySteps(
            ConsigneeTrackingInquiryService inquiry,
            ConsigneeAcceptanceService acceptance,
            BookingPartyQuery bookings,
            InMemoryAccessGrantRepository grants) {
        this.inquiry = inquiry;
        this.acceptance = acceptance;
        this.bookings = bookings;
        this.grants = grants;
    }

    @もし("荷受人が追跡番号 {string} の予約の最新の招待を受諾する")
    public void 最新の招待を受諾する(String trackingNumber) {
        BookingParties parties = bookings.findByTrackingNumber(trackingNumber).orElseThrow();
        List<AccessGrant> all = grants.all(parties.bookingId(), parties.consigneeCompanyId());
        // 同じ時刻に招待し直すので、開いた（招待中の）許可を選ぶ
        AccessGrant latest = all.stream()
                .filter(grant -> grant.status().isOpen())
                .max(Comparator.comparing(grant -> grant.invitedAt().instant()))
                .orElseThrow();
        acceptance.accept(actor(parties.consigneeCompanyId(), Role.CONSIGNEE), latest.id());
    }

    @もし("荷受人が追跡番号 {string} を照会する")
    public void 荷受人が照会する(String trackingNumber) {
        result = inquiry.inquire(actor(consigneeCompany(), Role.CONSIGNEE), trackingNumber);
    }

    @もし("別の企業の荷受人が追跡番号 {string} を照会する")
    public void 別の企業の荷受人が照会する(String trackingNumber) {
        result = inquiry.inquire(actor(OTHER_COMPANY, Role.CONSIGNEE), trackingNumber);
    }

    @もし("荷受人の役割でない利用者が追跡番号 {string} を照会する")
    public void 荷受人でない利用者が照会する(String trackingNumber) {
        result = inquiry.inquire(actor(consigneeCompany(), Role.SHIPPER), trackingNumber);
    }

    @ならば("照会の結果は {string} である")
    public void 照会の結果(String expected) {
        String actual =
                switch (result) {
                    case ConsigneeTrackingInquiryResult.Disclosed _ -> "開示された";
                    case ConsigneeTrackingInquiryResult.NotStarted _ -> "追跡が未開始";
                    case ConsigneeTrackingInquiryResult.Unavailable _ -> "照会できない";
                    case ConsigneeTrackingInquiryResult.Forbidden _ -> "照会できる役割ではない";
                };
        assertThat(actual).isEqualTo(expected);
    }

    @ならば("照会の結果の記録の対象は {string} である")
    public void 記録の対象(String expected) {
        String actual =
                switch (result) {
                    case ConsigneeTrackingInquiryResult.Unavailable(var attempt) ->
                        switch (attempt) {
                            case Attempt.NotRecorded _ -> "なし";
                            case Attempt.OnBooking booking -> "予約 " + booking.trackingNumber();
                            case Attempt.OnRevokedGrant _ -> "取り消された許可";
                        };
                    default -> "なし";
                };
        assertThat(actual).isEqualTo(expected);
    }

    @ならば("開示された追跡番号は {string} である")
    public void 追跡番号(String expected) {
        assertThat(disclosed().trackingNumber()).isEqualTo(expected);
    }

    @ならば("開示された到着予定は {string} である")
    public void 到着予定(String expected) {
        assertThat(disclosed().estimatedArrival()).isEqualTo(Instant.parse(expected));
    }

    @ならば("開示された現在状態は {string} である")
    public void 現在状態(String expected) {
        assertThat(disclosed().currentStatus()).isEqualTo(expected);
    }

    @ならば("開示された追跡の項目は {string} だけである")
    public void 開示された項目(String items) {
        List<String> actual = Arrays.stream(DisclosedTracking.class.getRecordComponents())
                .map(RecordComponent::getName)
                .map(ConsigneeTrackingInquirySteps::label)
                .toList();
        assertThat(actual).containsExactlyInAnyOrder(items.split("、"));
    }

    @ならば("開示された主要実績は {int} 件である")
    public void 主要実績の件数(int count) {
        assertThat(disclosed().milestones()).hasSize(count);
    }

    @ならば("開示された主要実績に実績の種類 {string} は含まれない")
    public void 主要実績に含まれない(String kind) {
        assertThat(disclosed().milestones())
                .noneMatch(milestone -> milestone.kind().equals(kind));
    }

    @ならば("開示された最終更新時刻がある")
    public void 最終更新時刻がある() {
        assertThat(disclosed().lastUpdatedAt()).isPresent();
    }

    @ならば("開示された追跡は確認中である")
    public void 確認中である() {
        assertThat(disclosed().underReview()).isTrue();
    }

    @ならば("開示された追跡は確認中でない")
    public void 確認中でない() {
        assertThat(disclosed().underReview()).isFalse();
    }

    @ならば("開示された追跡は鮮度超過である")
    public void 鮮度超過である() {
        assertThat(disclosed().freshnessExceeded()).isTrue();
    }

    @ならば("開示された追跡は鮮度超過でない")
    public void 鮮度超過でない() {
        assertThat(disclosed().freshnessExceeded()).isFalse();
    }

    @ならば("開示された次回の更新は {string} である")
    public void 次回の更新(String expected) {
        assertThat(disclosed().nextUpdateAt()).contains(Instant.parse(expected));
    }

    private DisclosedTracking disclosed() {
        return ((ConsigneeTrackingInquiryResult.Disclosed) result).tracking();
    }

    private CompanyId consigneeCompany() {
        // 受入の予約の荷受人企業（予約が確定している前提の固定の予約）
        return bookings.findByTrackingNumber("CTABCDEFGH2345").orElseThrow().consigneeCompanyId();
    }

    private static String label(String component) {
        return switch (component) {
            case "trackingNumber" -> "追跡番号";
            case "estimatedArrival" -> "到着予定";
            case "currentStatus" -> "現在状態";
            case "milestones" -> "主要実績";
            case "lastUpdatedAt" -> "最終更新時刻";
            case "underReview" -> "確認中";
            case "freshnessExceeded" -> "鮮度超過";
            case "nextUpdateAt" -> "次回の更新";
            default -> component;
        };
    }

    private static AuthenticatedActor actor(CompanyId company, Role role) {
        return new AuthenticatedActor(CONSIGNEE_USER, company, Set.of(role), "荷受人 花子", "荷受人株式会社");
    }
}
