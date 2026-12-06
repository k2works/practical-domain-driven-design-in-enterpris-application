package com.example.cargotracker.identity.interfaces.web;

import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryResult;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryResult.Attempt;
import com.example.cargotracker.identity.application.internal.queryservices.ConsigneeTrackingInquiryService;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * 荷受人の追跡の照会（C-11。US-10 AC1〜AC6。W14 の Bolt 93）。荷受人だけ（{@code /consignee/**}）。追跡番号を入れると、受諾済みの参照許可が
 * ある予約の、到着予定・現在状態・主要実績・最終更新時刻だけを日本語と英語で示す。照会できないとき（存在しない追跡番号・許可のない予約・
 * 招待中・取消し済み・ほかの企業）は、理由を示さず同じ文を 200 で示す（予約があるかを知らせない。BR-07）。予約があるのに許可がないときだけ、
 * 範囲外の試行として記録する（トランザクションの外。取り消された許可があればその許可として。US-10 AC4）。照会は読むだけなので GET にする。
 */
@Controller
@RequestMapping(ConsigneeTrackingController.PATH)
public class ConsigneeTrackingController {

    static final String PATH = "/consignee/tracking";

    private static final String VIEW = "identity/consignee/tracking";

    private final ConsigneeTrackingInquiryService inquiryService;
    private final IdentityOutOfScopeResponder outOfScope;

    public ConsigneeTrackingController(
            ConsigneeTrackingInquiryService inquiryService, IdentityOutOfScopeResponder outOfScope) {
        this.inquiryService = inquiryService;
        this.outOfScope = outOfScope;
    }

    /** 入力欄と、入力された追跡番号の照会の結果。 */
    @GetMapping
    public String show(@RequestParam(required = false) String trackingNumber, AuthenticatedActor actor, Model model) {
        if (trackingNumber == null) {
            return VIEW;
        }
        model.addAttribute("enteredNumber", trackingNumber.strip());
        switch (inquiryService.inquire(actor, trackingNumber)) {
            case ConsigneeTrackingInquiryResult.Disclosed disclosed -> {
                model.addAttribute("tracking", ConsigneeTrackingViews.view(disclosed.tracking()));
                model.addAttribute("contactHours", ConsigneeTrackingViews.contactHours());
            }
            case ConsigneeTrackingInquiryResult.NotStarted _ -> model.addAttribute("notStarted", true);
            case ConsigneeTrackingInquiryResult.Unavailable(var attempt) -> {
                record(actor, attempt);
                model.addAttribute("unavailable", true);
            }
            case ConsigneeTrackingInquiryResult.Forbidden _ -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return VIEW;
    }

    private void record(AuthenticatedActor actor, Attempt attempt) {
        switch (attempt) {
            case Attempt.OnBooking booking -> outOfScope.recordBooking(actor, booking.trackingNumber());
            case Attempt.OnRevokedGrant grant -> outOfScope.recordGrant(actor, grant.grantId());
            case Attempt.NotRecorded _ -> {}
        }
    }
}
