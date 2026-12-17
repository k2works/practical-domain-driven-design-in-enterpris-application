package com.example.cargotracker.booking.interfaces.api.internal;

import com.example.cargotracker.booking.application.internal.commandservices.RouteReassignmentCommandService;
import com.example.cargotracker.booking.application.internal.commandservices.RouteReassignmentOutcome;
import com.example.cargotracker.booking.interfaces.api.RouteReassignment;
import com.example.cargotracker.booking.interfaces.api.RouteReassignmentReceipt;
import com.example.cargotracker.booking.interfaces.api.RouteReassignmentRequest;
import org.springframework.stereotype.Component;

/**
 * 予約の公開 API（経路の割当て直し）のインバウンドアダプター（US-08 AC1。Bolt 84-2）。入力ポートに委ね、結果を公開 API の受領の型に
 * 変える。理由はドメインの値の名前ではなく公開 API の定数で返す（前例 {@link TransportPhaseNotificationAdapter}）。
 */
@Component
public class RouteReassignmentAdapter implements RouteReassignment {

    private final RouteReassignmentCommandService commandService;

    public RouteReassignmentAdapter(RouteReassignmentCommandService commandService) {
        this.commandService = commandService;
    }

    @Override
    public RouteReassignmentReceipt reassign(RouteReassignmentRequest request) {
        return receipt(commandService.reassign(
                request.quotationId(),
                request.routingCaseNumber(),
                request.previousRouteVersionNo(),
                request.routeVersionNo(),
                request.confirmedBy(),
                request.confirmedAt(),
                request.amendmentTriggered()));
    }

    private static RouteReassignmentReceipt receipt(RouteReassignmentOutcome outcome) {
        return switch (outcome) {
            case REASSIGNED -> new RouteReassignmentReceipt.Reassigned();
            case ALREADY_REASSIGNED -> new RouteReassignmentReceipt.AlreadyReassigned();
            case BOOKING_NOT_FOUND -> notReassigned(RouteReassignmentReceipt.NotReassigned.BOOKING_NOT_FOUND);
            case BOOKING_CANCELLED -> notReassigned(RouteReassignmentReceipt.NotReassigned.BOOKING_CANCELLED);
            case BOOKING_COMPLETED -> notReassigned(RouteReassignmentReceipt.NotReassigned.BOOKING_COMPLETED);
            case BOOKING_UNDER_AMENDMENT ->
                notReassigned(RouteReassignmentReceipt.NotReassigned.BOOKING_UNDER_AMENDMENT);
            case PREVIOUS_VERSION_MISMATCH ->
                notReassigned(RouteReassignmentReceipt.NotReassigned.PREVIOUS_VERSION_MISMATCH);
            case AMENDMENT_NOT_PENDING -> notReassigned(RouteReassignmentReceipt.NotReassigned.AMENDMENT_NOT_PENDING);
        };
    }

    private static RouteReassignmentReceipt notReassigned(String reason) {
        return new RouteReassignmentReceipt.NotReassigned(reason);
    }
}
