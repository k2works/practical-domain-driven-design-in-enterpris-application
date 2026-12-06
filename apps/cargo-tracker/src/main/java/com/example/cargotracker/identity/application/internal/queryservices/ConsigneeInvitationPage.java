package com.example.cargotracker.identity.application.internal.queryservices;

import com.example.cargotracker.identity.domain.model.aggregates.AccessGrant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 荷受人の招待の画面に要る値の照会の結果（US-19。W14 の Bolt 90）。
 */
public sealed interface ConsigneeInvitationPage {

    /**
     * 招待の画面を開ける。
     *
     * @param trackingNumber 追跡番号
     * @param consigneeCompanyId 予約の荷受人企業
     * @param consigneeCompanyName 荷受人企業の名前
     * @param existing 同じ予約・荷受人への、招待中か受諾済みの許可
     */
    record Found(
            String trackingNumber, UUID consigneeCompanyId, String consigneeCompanyName, Optional<AccessGrant> existing)
            implements ConsigneeInvitationPage {
        public Found {
            Objects.requireNonNull(trackingNumber, "trackingNumber");
            Objects.requireNonNull(consigneeCompanyId, "consigneeCompanyId");
            Objects.requireNonNull(consigneeCompanyName, "consigneeCompanyName");
            Objects.requireNonNull(existing, "existing");
        }
    }

    /** 予約がない。 */
    record NotFound() implements ConsigneeInvitationPage {}

    /** 他社の予約。試行の記録は呼び手が行う。 */
    record OutOfScope() implements ConsigneeInvitationPage {}

    /** 招待できる役割でない。 */
    record Forbidden() implements ConsigneeInvitationPage {}
}
