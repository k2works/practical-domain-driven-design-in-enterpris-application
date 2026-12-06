package com.example.cargotracker.booking.application.internal.queryservices;

import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.CompanyId;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 予約の当事者の照会（US-19。W14 の Bolt 90）。追跡番号から、荷主企業と荷受人企業を返す。予約の中身は返さない。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code BookingConfiguration} が担う。
 */
@Service
public class BookingPartyQueryService {

    private final BookingRepository repository;

    public BookingPartyQueryService(BookingRepository repository) {
        this.repository = repository;
    }

    /** 当事者。追跡番号の形が誤り・予約がない・荷受人が分からない予約なら空。 */
    @Transactional(readOnly = true)
    public Optional<Parties> find(String trackingNumber) {
        return TrackingNumber.parse(trackingNumber)
                .flatMap(repository::findByTrackingNumber)
                .flatMap(BookingPartyQueryService::parties);
    }

    private static Optional<Parties> parties(Booking booking) {
        return booking.consigneeCompanyId()
                .map(consignee -> new Parties(
                        booking.id().value(), booking.trackingNumber().value(), booking.shipperCompanyId(), consignee));
    }

    /** 当事者。 */
    public record Parties(
            java.util.UUID bookingId,
            String trackingNumber,
            CompanyId shipperCompanyId,
            CompanyId consigneeCompanyId) {}
}
