package com.example.cargotracker.shared.domain;

/**
 * 担当範囲の外の試行を記録する対象の種類（Bolt 38f、ADR-019）。監査記録の {@code target_type}（{@code VARCHAR(50)}）に名前で書く。
 * 予約の側（38f2）は確定の対象が見積りなので {@link #QUOTATION} を使い、値を足さない。経路設計・追跡の側（38g）の値を足した。
 */
public enum ScopedResourceKind {
    /** 輸送要求（ID は輸送要求番号。例 {@code TR-2026-0001}）。 */
    TRANSPORT_REQUEST,
    /** 見積り（ID は {@code 輸送要求番号/見積り番号}。例 {@code TR-2026-0001/2}）。 */
    QUOTATION,
    /** 経路設計案件（ID は案件番号。例 {@code RC-2026-0001}。Bolt 38g）。 */
    ROUTING_CASE,
    /** 追跡記録（ID は追跡番号。Bolt 38g）。 */
    TRACKING_RECORD,
    /** 有人案件（問い合わせ。ID は受付番号。例 {@code SC-2026-0001}。Bolt 42、US-23 AC3）。 */
    SERVICE_CASE,
    /** 貨物予約（ID は追跡番号。荷主の C-07 と変更・取消しの申請。Bolt 64）。 */
    BOOKING,
    /** 参照許可（ID は許可の ID。荷受人の招待の受諾の画面。W14 の Bolt 91、US-19）。 */
    ACCESS_GRANT
}
