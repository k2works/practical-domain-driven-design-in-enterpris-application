package com.example.cargotracker.booking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.booking.domain.model.aggregates.Booking;
import com.example.cargotracker.booking.domain.model.entities.BookingVersion;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingStatus;
import com.example.cargotracker.shared.domain.UtcInstant;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import java.time.Instant;

/** 再設計で確定した新しい経路版の予約への割当て直し（US-08 AC1、B-INV-08。Bolt 84-2）の確かめのステップ。 */
public class RouteReassignmentSteps {

    private final InMemoryBookingRepository bookings;

    public RouteReassignmentSteps(InMemoryBookingRepository bookings) {
        this.bookings = bookings;
    }

    @ならば("予約の現在の合意は案件 {string} の経路版 {int} で、確定の時刻は {string} である")
    public void 現在の合意の経路版(String caseNumber, int routeVersionNo, String committedAt) {
        BookingVersion agreed = booking().agreedVersion();
        assertThat(agreed.terms().routingCaseNumber()).isEqualTo(caseNumber);
        assertThat(agreed.terms().routeVersionNo()).isEqualTo(routeVersionNo);
        assertThat(agreed.committedAt()).isEqualTo(new UtcInstant(Instant.parse(committedAt)));
    }

    @かつ("予約版 {int} は案件 {string} の経路版 {int} のまま残り、予約版は {int} 件である")
    public void 前の予約版が残る(int versionNo, String caseNumber, int routeVersionNo, int count) {
        Booking booking = booking();
        assertThat(booking.versions()).hasSize(count);
        BookingVersion version = booking.versions().get(versionNo - 1);
        assertThat(version.terms().routingCaseNumber()).isEqualTo(caseNumber);
        assertThat(version.terms().routeVersionNo()).isEqualTo(routeVersionNo);
    }

    @かつ("予約の状態は {string} のままである")
    public void 予約の状態(String status) {
        assertThat(booking().status()).isEqualTo(bookingStatus(status));
    }

    private Booking booking() {
        assertThat(bookings.findAll()).hasSize(1);
        return bookings.findAll().getFirst();
    }

    private static BookingStatus bookingStatus(String name) {
        return switch (name) {
            case "確定" -> BookingStatus.CONFIRMED;
            case "輸送中" -> BookingStatus.IN_TRANSIT;
            default -> throw new IllegalArgumentException("知らない予約の状態: " + name);
        };
    }
}
