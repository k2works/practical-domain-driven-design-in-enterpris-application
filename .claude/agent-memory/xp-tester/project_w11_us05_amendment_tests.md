---
name: project-w11-us05-amendment-tests
description: W11（Bolt 62〜68・72）US-05 の申請・判断・引き継ぎと US-17 照会・UI 組分けのテストレビューの未解消点（2026-11-30）
metadata:
  type: project
---

W11 の週レビュー（9182a00f09..a65beae469）で見つけた、テストの穴。

- 本予約の確定と条件の変更・取下げの競合は「確定が先」の向きだけ（TransportRequestRevisionIntegrationTest）。変更・取下げが先でコミット前に確定が重なる向きがない
- 確定の中の輸送要求の予約確定済みの通知が NotBooked のときのロールバック（予約・サガが残らない）は単体の例外だけで、PostgreSQL で未検証
- 申請（AmendmentCommandService.request）の本物の追跡の行ロック経路（予約→追跡）の並行は未検証。AmendmentRequestPersistenceIntegrationTest はサガなし＋モックの gate で追跡を通らない
- 判断 POST の成功を本物のフィルターで通す陽性の対照がない（BookingAssignedScopeSecurityIntegrationTest は GET だけ。コントローラーテストは addFilters=false）
- AmendmentCaseOpener の 4,000 文字の切り詰めは境界ちょうどのテストがない（<= を < にする変異が生存の見込み）
- AuditTrailSecurityIntegrationTest の監査担当者の陽性は「ログインの成功」の文字列だけで、共有 DB の他テストの行でも通る
- HandOverAmendmentUiSteps の待ちは 250ms×40=10 秒で、統合テストの 30 秒と不揃い
- 変更中（AMENDING）×集荷は bolt_65 の残りに既知（通しの検証なし）

**Why:** 申請・予約・追跡の 3 者の状態とロック順が Bolt をまたいで組み合わさるため、単一 Bolt のテストが拾わない。
**How to apply:** US-05 の後続（#56 の確定済みへの戻し等）や W12 のレビューで、上の穴が埋まったかを最初に確かめる。関連 [[project-bolt20-shipper-approval-tests]]
