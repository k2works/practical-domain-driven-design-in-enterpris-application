package com.example.cargotracker.identity.interfaces.web;

import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.Role;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

/**
 * ルート（{@code /}）。ログインした利用者を役割のホームへ移す（UI 設計「ホーム」。Bolt 3 の画面の入口の一覧を置き換えた）。
 * 役割とホームの対応はここだけに置く（ログインの後もここを通る。Bolt 14 レビュー）。経路設計者は Bolt 17、追跡管理者は Bolt 26、システム管理者は
 * Bolt 34、データ責任者は Bolt 39c で足した。カスタマーサポートは画面を作った Bolt 40 で足し忘れ、後で S-14 にした。データ責任者はほかの業務の
 * 役割と重ねられるので、重ねた利用者のホームは先に当たる役割のもの。すべての役割がホームを持つことは RoleHomeSecurityIntegrationTest が
 * 確かめる。ホームのない役割は、行き先が循環しないよう A-04 にする。未認証なら Spring Security が A-01 へ移す。
 */
@Controller
public class HomeController {

    /** 役割のホーム。上から順に、持っている役割で最初に当たるものを使う。 */
    private static final List<Map.Entry<Role, String>> HOMES = List.of(
            Map.entry(Role.SHIPPER, "/customer/transport-requests"),
            Map.entry(Role.CONSIGNEE, "/consignee/invitations"),
            Map.entry(Role.SALES, "/staff/transport-requests"),
            Map.entry(Role.ROUTE_DESIGNER, "/staff/routing-cases"),
            Map.entry(Role.TRACKING_MANAGER, "/staff/tracking-records"),
            Map.entry(Role.CUSTOMER_SUPPORT, "/staff/service-cases"),
            Map.entry(Role.SYSTEM_ADMIN, "/staff/users"),
            Map.entry(Role.DATA_STEWARD, "/staff/external-data/ingestions/new"),
            Map.entry(Role.AUDITOR, "/staff/kpi-observations"));

    @GetMapping("/")
    public String home(AuthenticatedActor actor) {
        return HOMES.stream()
                .filter(home -> actor.hasRole(home.getKey()))
                .findFirst()
                .map(home -> "redirect:" + home.getValue())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}
