package com.example.cargotracker.tracking.application.internal.outboundservices.acl;

import com.example.cargotracker.booking.interfaces.api.BookingAmendmentQuery;
import com.example.cargotracker.booking.interfaces.api.BookingAmendmentState;

/**
 * 腐敗防止層。予約の公開 API（変更中かどうかの照会）を呼び、予約の型をこの層の外に出さない（ADR-014・015。D-199 の H-3b。Bolt 107-3）。
 */
public class BookingAmendmentStates {

    private final BookingAmendmentQuery query;

    public BookingAmendmentStates(BookingAmendmentQuery query) {
        this.query = query;
    }

    /**
     * 予約の変更の承認が起こした再設計の確定を受けてよいか。予約が変更中か、予約の合意がすでに新しい経路版のときだけ受ける。予約が引けないときは
     * 受ける（従来どおり）。
     *
     * @param trackingNumber 追跡番号の表記
     * @param routeVersionNo 新しい経路版番号
     */
    public boolean acceptsAmendmentRedesign(String trackingNumber, int routeVersionNo) {
        return query.findByTrackingNumber(trackingNumber)
                .map(state -> state.amending() || state.agreedRouteVersionNo() == routeVersionNo)
                .orElse(true);
    }

    /**
     * 予約の変更の承認によらない再設計（外部情報の更新・期限超過など）の確定を受けてよいか。予約が新しい経路版を受けないとき（変更中で、承認した変更が
     * 経路に影響しない）は、予約の合意がすでに新しい経路版のときだけ受ける。追跡だけが置き換わって予約の合意と食い違うのを防ぐ（D-204。Bolt 118-1）。
     * 予約が引けないときは受ける（従来どおり）。
     *
     * @param trackingNumber 追跡番号の表記
     * @param routeVersionNo 新しい経路版番号
     */
    public boolean acceptsRedesign(String trackingNumber, int routeVersionNo) {
        return query.findByTrackingNumber(trackingNumber)
                .map(state -> !refusesNewRoute(state) || state.agreedRouteVersionNo() == routeVersionNo)
                .orElse(true);
    }

    private static boolean refusesNewRoute(BookingAmendmentState state) {
        return state.amending() && !state.routeAffected();
    }
}
