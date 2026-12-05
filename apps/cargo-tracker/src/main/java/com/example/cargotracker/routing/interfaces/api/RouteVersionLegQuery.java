package com.example.cargotracker.routing.interfaces.api;

import java.util.List;
import java.util.OptionalInt;

/**
 * 確定した経路版の区間の照会（経路設計の公開 API。ADR-015、units.md の U3 → U2「有効な経路予定と版」。Bolt 25）。追跡が DE-07 を受けて、
 * 予定として採用する区間を引く。経路版は不変なので、確定した区間と同じものが返る。候補の算出の内部過程は公開しない。
 */
public interface RouteVersionLegQuery {

    /**
     * 確定の記録を持つ経路版（確定と、確定の後の再設計要・旧版）の、確定の記録の候補の区間を区間の順に返す（再設計要でも確定のときの
     * 区間を返す。旧情報版の保持。Bolt 37d）。
     *
     * @param routingCaseNumber 案件番号の表記
     * @param routeVersionNo 経路版番号
     * @return 区間の列。案件・経路版がない、または確定の記録を持たない経路版なら空
     */
    List<RouteVersionLeg> confirmedLegsOf(String routingCaseNumber, int routeVersionNo);

    /**
     * 案件の現在の確定した経路版の番号（状態が確定の経路版。再設計要・旧版は含まない）。追跡の開始が、本予約の確定（DE-07）の後に
     * 再設計で新しい経路版が確定していたとき（再設計の確定のイベントが先に処理され、追跡記録がなくて読み飛ばされた順）に、DE-07 の
     * 経路版でなく新しい経路版で始めるために使う（W13-C-1。Bolt 89）。
     *
     * @param routingCaseNumber 案件番号の表記
     * @return 現在の確定した経路版の番号。案件がない、案件番号の形でない、確定した経路版がなければ空
     */
    OptionalInt currentConfirmedVersionNo(String routingCaseNumber);
}
