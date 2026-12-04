package com.example.cargotracker.quotation.interfaces.api.internal;

import com.example.cargotracker.quotation.application.internal.commandservices.RouteReplacementService;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRoute;
import com.example.cargotracker.quotation.domain.model.valueobjects.AssignedRouteLeg;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacement;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacementReceipt;
import com.example.cargotracker.quotation.interfaces.api.RouteReplacementRequest;
import org.springframework.stereotype.Component;

/**
 * 見積りの公開 API（経路の差し替え）のインバウンドアダプター（US-08 AC1。Bolt 84-1）。依頼を割り当てた経路に変えて入力ポートに委ね、
 * 結果を公開 API の受領の型に変える。不正な依頼は再配信しても変わらないため、例外にして listener を戻さず、理由で返す。
 * 理由はドメインの値の名前ではなく公開 API の定数で返す。
 */
@Component
public class RouteReplacementAdapter implements RouteReplacement {

    private final RouteReplacementService service;

    public RouteReplacementAdapter(RouteReplacementService service) {
        this.service = service;
    }

    @Override
    public RouteReplacementReceipt reassign(RouteReplacementRequest request) {
        AssignedRoute route;
        try {
            route = toAssignedRoute(request);
        } catch (IllegalArgumentException _) {
            return new RouteReplacementReceipt.NotReplaced(RouteReplacementReceipt.NotReplaced.INVALID_REQUEST);
        }
        return service.reassign(request.quotationId(), route, request.previousRouteVersionNo())
                .<RouteReplacementReceipt>map(result -> switch (result) {
                    case REPLACED -> new RouteReplacementReceipt.Replaced();
                    case ALREADY_REPLACED -> new RouteReplacementReceipt.AlreadyReplaced();
                    case PREVIOUS_VERSION_MISMATCH ->
                        new RouteReplacementReceipt.NotReplaced(
                                RouteReplacementReceipt.NotReplaced.PREVIOUS_VERSION_MISMATCH);
                    case NOT_REPLACEABLE ->
                        new RouteReplacementReceipt.NotReplaced(RouteReplacementReceipt.NotReplaced.NOT_REPLACEABLE);
                    case RETIRED ->
                        new RouteReplacementReceipt.NotReplaced(RouteReplacementReceipt.NotReplaced.RETIRED);
                    case ALREADY_BOOKED ->
                        new RouteReplacementReceipt.NotReplaced(RouteReplacementReceipt.NotReplaced.ALREADY_BOOKED);
                })
                .orElseGet(() -> new RouteReplacementReceipt.NotReplaced(
                        RouteReplacementReceipt.NotReplaced.QUOTATION_NOT_FOUND));
    }

    private static AssignedRoute toAssignedRoute(RouteReplacementRequest request) {
        return new AssignedRoute(
                request.routingCaseNumber(),
                request.routeVersionNo(),
                request.confirmedAt(),
                request.legs().stream()
                        .map(leg -> new AssignedRouteLeg(
                                leg.voyageNumber(), leg.load(), leg.discharge(), leg.departureAt(), leg.arrivalAt()))
                        .toList());
    }
}
