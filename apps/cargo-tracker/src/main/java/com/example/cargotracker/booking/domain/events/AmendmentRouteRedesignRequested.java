package com.example.cargotracker.booking.domain.events;

import com.example.cargotracker.shared.annotation.ddd.DomainEvent;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.UUID;

/**
 * DE-37 予約の変更の承認で、経路の再設計を依頼した（US-05 AC4。Bolt 99-2）。営業担当者が変更を「経路に影響する」として承認したときに、同じ
 * トランザクションで出す。経路設計が購読して、予約が合意している経路版（確定済み）を再設計要にする（DE-06 が続く）。業務キーは予約 ID と
 * 申請番号。イベントはドメインの型を持たない。
 *
 * @param bookingId 予約 ID
 * @param trackingNumber 追跡番号の表記
 * @param requestNo 承認した申請の番号
 * @param routingCaseNumber 予約が合意している経路版の案件番号の表記
 * @param routeVersionNo 予約が合意している経路版の番号
 * @param requestedAt 承認の時刻
 */
@DomainEvent
public record AmendmentRouteRedesignRequested(
        UUID bookingId,
        String trackingNumber,
        int requestNo,
        String routingCaseNumber,
        int routeVersionNo,
        UtcInstant requestedAt) {}
