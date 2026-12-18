package com.example.cargotracker.booking.application.internal.commandservices;

import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.Role;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * 変更中の予約の入口（変更・取消しの申請、判断、確定、取消し、再見積り）が共通に通る前段（Bolt 110-3。レビュー J-6）。役割、予約の存在、担当範囲を
 * この順に確かめ、通ったら予約の行を押さえて返す（ADR-029 の順の先頭。予約→見積り→追跡）。古い版の判定は、入口ごとに意味が違う
 * （申請と判断は理由の列挙、確定・取消し・再見積りは古い版そのもの）ので、呼び出し側のサービスに残す。結果の型を入口ごとに変えないよう、
 * ここでは閉じた結果だけを返し、各サービスが自分の結果の型へ写す。
 */
final class AmendmentBookingLock {

    /** 前段の結果。 */
    sealed interface Result {
        /** 役割が足りない。 */
        record Forbidden() implements Result {}

        /** 追跡番号の予約がない。 */
        record NotFound() implements Result {}

        /** 予約はあるが、操作する人の担当範囲の外。 */
        record OutOfScope() implements Result {}

        /** 通った。予約の行を押さえてある。 */
        record Locked(Booking booking) implements Result {}
    }

    private final BookingRepository repository;

    AmendmentBookingLock(BookingRepository repository) {
        this.repository = repository;
    }

    /** 営業担当者が、担当企業の予約を押さえる（B-INV-10）。 */
    Result forSales(AuthenticatedActor operator, String trackingNumber) {
        if (!operator.hasRole(Role.SALES)) {
            return new Result.Forbidden();
        }
        return lockIf(trackingNumber, found -> operator.handlesCompany(found.shipperCompanyId()));
    }

    /** 荷主担当者が、自社の予約を押さえる（BR-07）。 */
    Result forShipper(AuthenticatedActor operator, String trackingNumber) {
        if (!operator.hasRole(Role.SHIPPER)) {
            return new Result.Forbidden();
        }
        return lockIf(trackingNumber, found -> found.shipperCompanyId().equals(operator.companyId()));
    }

    private Result lockIf(String trackingNumber, Predicate<Booking> inScope) {
        Optional<Booking> found = TrackingNumber.parse(trackingNumber).flatMap(repository::findByTrackingNumber);
        if (found.isEmpty()) {
            return new Result.NotFound();
        }
        if (!inScope.test(found.get())) {
            return new Result.OutOfScope();
        }
        return new Result.Locked(repository.findByIdForUpdate(found.get().id()).orElseThrow());
    }
}
