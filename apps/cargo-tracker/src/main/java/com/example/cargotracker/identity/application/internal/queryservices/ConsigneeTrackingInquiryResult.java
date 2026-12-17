package com.example.cargotracker.identity.application.internal.queryservices;

import com.example.cargotracker.identity.domain.model.valueobjects.DisclosedTracking;
import java.util.Objects;
import java.util.UUID;

/**
 * 荷受人の追跡の照会（C-11）の結果（US-10 AC1〜AC5。W14 の Bolt 93）。照会できない理由は 1 つの型 {@link Unavailable} にまとめ、画面の応答を
 * 同じにする（存在しない追跡番号・許可のない予約・招待中・取消し済み・ほかの企業のどれかを知らせない。BR-07）。
 */
public sealed interface ConsigneeTrackingInquiryResult {

    /**
     * 開示した追跡。参照許可（受諾済み）がある予約の、開示範囲の項目。
     *
     * @param tracking 開示した追跡
     */
    record Disclosed(DisclosedTracking tracking) implements ConsigneeTrackingInquiryResult {
        public Disclosed {
            Objects.requireNonNull(tracking, "tracking");
        }
    }

    /**
     * 参照許可はあるが、追跡の記録がまだない。
     *
     * @param trackingNumber 追跡番号の正規の表記
     */
    record NotStarted(String trackingNumber) implements ConsigneeTrackingInquiryResult {
        public NotStarted {
            Objects.requireNonNull(trackingNumber, "trackingNumber");
        }
    }

    /**
     * 照会できない。理由は示さない。範囲外の試行として記録する対象は {@code attempt}（呼び手が、トランザクションの外で記録する）。
     *
     * @param attempt 記録する対象
     */
    record Unavailable(Attempt attempt) implements ConsigneeTrackingInquiryResult {
        public Unavailable {
            Objects.requireNonNull(attempt, "attempt");
        }
    }

    /** 荷受人の役割でない。 */
    record Forbidden() implements ConsigneeTrackingInquiryResult {}

    /** 範囲外の試行として記録する対象。 */
    sealed interface Attempt {

        /** 記録しない（存在しない追跡番号。対象がない）。 */
        record NotRecorded() implements Attempt {}

        /**
         * 予約の追跡番号で記録する（予約があるのに、受諾済みの許可がない）。
         *
         * @param trackingNumber 追跡番号の正規の表記
         */
        record OnBooking(String trackingNumber) implements Attempt {
            public OnBooking {
                Objects.requireNonNull(trackingNumber, "trackingNumber");
            }
        }

        /**
         * 取り消された許可の ID で記録する（取消し後の試行。US-10 AC4）。
         *
         * @param grantId 取り消された許可の ID
         */
        record OnRevokedGrant(UUID grantId) implements Attempt {
            public OnRevokedGrant {
                Objects.requireNonNull(grantId, "grantId");
            }
        }
    }
}
