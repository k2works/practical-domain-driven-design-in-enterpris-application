package com.example.cargotracker.identity.domain.events;

import com.example.cargotracker.shared.annotation.ddd.DomainEvent;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.util.UUID;

/**
 * DE-15 参照許可を取り消した（US-19 AC4。IA-INV-06。W14 の Bolt 92）。荷主担当者が取り消したとき、取消しのトランザクションで出す。
 * 追跡などほかのコンテキストは、このイベントを購読しない。荷受人への開示は、許可の状態を request ごとに引いて判断する
 * （許可の写しを持たない。取消し直後から既存の session でも参照できないことを、この引き方が守る）。監査記録は取消しのサービスが同期に書く。
 *
 * @param grantId 参照許可の ID
 * @param bookingId 予約 ID
 * @param consigneeCompanyId 荷受人企業の ID
 * @param revokedAt 取消しの時刻
 */
@DomainEvent
public record AccessGrantRevoked(UUID grantId, UUID bookingId, UUID consigneeCompanyId, UtcInstant revokedAt) {}
