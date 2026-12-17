package com.example.cargotracker.quotation.domain.events;

import com.example.cargotracker.shared.annotation.ddd.DomainEvent;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.UUID;

/**
 * DE-35 見積りに割り当てた経路版を差し替えた（US-08 AC1。Bolt 84-1）。再設計で確定した新しい経路版に差し替えた。見積り（輸送要求を
 * 荷主承認待ちに戻す）が購読する。荷主の承認が済んでいた見積りは承認を取り消して荷主承認待ちに戻る（荷主の再承認）。業務キーは見積り ID と
 * 経路版（案件番号・経路版番号）。イベントはドメインの型を持たない。
 *
 * @param quotationId 見積り ID
 * @param quotationNo 見積り番号
 * @param transportRequestId 輸送要求 ID
 * @param transportRequestVersionNo 見積りの対象の輸送要求の版番号
 * @param routingCaseNumber 案件番号の表記
 * @param routeVersionNo 差し替えた新しい経路版番号
 * @param previousRouteVersionNo 差し替え前の経路版番号
 * @param approvalRevoked 荷主の承認を取り消したか（承認済みの見積りだったとき true）
 * @param replacedAt 差し替え時刻
 */
@DomainEvent
public record QuotationRouteReplaced(
        UUID quotationId,
        int quotationNo,
        UUID transportRequestId,
        int transportRequestVersionNo,
        String routingCaseNumber,
        int routeVersionNo,
        int previousRouteVersionNo,
        boolean approvalRevoked,
        UtcInstant replacedAt) {}
