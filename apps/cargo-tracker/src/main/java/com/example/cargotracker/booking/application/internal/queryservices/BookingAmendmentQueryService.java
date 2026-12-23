package com.example.cargotracker.booking.application.internal.queryservices;

import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.aggregates.BookingRepository;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 予約の変更中かどうかの照会（D-199 の H-3b。Bolt 107-3）。追跡番号から、変更中か・現在の合意の経路版番号だけを返す。
 *
 * <p>{@code @Service} は JIG がユースケースとして読むための印で、部品探索の対象にはしない。組み立ては {@code BookingConfiguration} が担う。
 */
@Service
public class BookingAmendmentQueryService {

    private final BookingRepository repository;

    public BookingAmendmentQueryService(BookingRepository repository) {
        this.repository = repository;
    }

    /** 変更中かどうかと、現在の合意の経路版番号。追跡番号の形が誤り・予約がないなら空。 */
    @Transactional(readOnly = true)
    public Optional<State> find(String trackingNumber) {
        return TrackingNumber.parse(trackingNumber)
                .flatMap(repository::findByTrackingNumber)
                .map(BookingAmendmentQueryService::stateOf);
    }

    private static State stateOf(Booking booking) {
        return new State(
                booking.status() == BookingStatus.AMENDING,
                booking.agreedVersion().terms().routeVersionNo(),
                booking.amendmentAffectsRoute());
    }

    /** 予約の変更中かどうか。 */
    public record State(boolean amending, int agreedRouteVersionNo, boolean routeAffected) {}
}
