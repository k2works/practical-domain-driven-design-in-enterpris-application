package com.example.cargotracker.booking.application.internal.queryservices;

import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 経路設計の画面に出す、承認した変更の申請の照会（D-200。Bolt 122）。変更中の予約で、経路に影響する変更として承認した直近の申請を返す。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code BookingConfiguration} が担う。
 */
@Service
public class BookingAmendmentRequestQueryService {

    private final BookingRepository repository;

    public BookingAmendmentRequestQueryService(BookingRepository repository) {
        this.repository = repository;
    }

    /** 経路に影響する変更として承認した申請。案件が予約の合意の経路版の案件と違うなら空。 */
    @Transactional(readOnly = true)
    public Optional<AmendmentRequest> findApprovedRouteChange(UUID transportRequestId, String routingCaseNumber) {
        return repository
                .findByTransportRequestId(transportRequestId)
                .filter(booking ->
                        booking.agreedVersion().terms().routingCaseNumber().equals(routingCaseNumber))
                .flatMap(Booking::routeAffectingAmendmentRequest);
    }
}
