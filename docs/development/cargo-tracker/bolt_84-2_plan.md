---
type: Plan
title: "Bolt 84-2 計画 - 確定済みの予約へ新しい経路版を新しい予約版で割り当てる（US-08 AC1 の予約側）"
description: "W13 の Bolt 84-2（機能、SP 0）の計画。再設計で確定した新しい経路版を、貨物予約に新しい予約版（確定済み）として割り当てる。予約確定済みの見積りは経路を差し替え、荷主の承認は残す。追跡は Bolt 84-3。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-04T05:48:03Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-04T04:11:16Z }
  - { by: human:kakimomokuri, at: 2026-12-04T05:48:04Z }
---

# Bolt 84-2 計画 - 確定済みの予約へ新しい経路版を新しい予約版で割り当てる（US-08 AC1 の予約側）

[W13 計画](iteration_plan-W13.md)の Bolt 84-2。[Bolt 84-1](bolt_84-1_plan.md) で、見積りの割り当てた経路版を新しい経路版に差し替えるところまで終えた（予約確定済みの見積りは `ALREADY_BOOKED` で拒否している）。この Bolt で、貨物予約へ新しい経路版を割り当てる（B-INV-08）。追跡は 84-3。SP は 0。

**状態**: **承認済み（2026-12-04、human:kakimomokuri。CP-842-1〜3 は人の回答、CP-842-4・5 は推奨のまま）。実装は完了し、ゲートは成功し、報告は承認済みです（2026-12-04、human:kakimomokuri）。**

## 調べて分かったこと（2026-12-04。ファイルを読んで確かめた）

| # | 事実 | 影響 |
| :--- | :--- | :--- |
| F-1 | 予約 `Booking` は不変の予約版 `BookingVersion`（予約条件 `BookingTerms`、確定者、確定の時刻）の列を持つ。`BookingTerms` は案件番号と経路版番号を持つ。現在の合意は確定した版のうち番号が最大（`agreedVersion`）。変更中の版は確定者・時刻を持たず、確定済みに戻す操作はない（B-INV-08、Bolt 65-1） | 新しい予約版は、経路版番号だけを更新した前の版の写しで、確定済みとして足す操作を予約に新設する |
| F-2 | 予約は見積りの公開 API だけに依存し、経路設計には依存しない。見積り→予約の依存を作ると循環する | 経路設計の listener が DE-34 で予約の公開 API を呼ぶ（CP-842-1）。経路設計→予約の依存が新しくできる。循環はしない |
| F-3 | 公開 API は `<コンテキスト>.interfaces.api`、実装は `interfaces.api.internal` のアダプター（`PublicApiArchitectureTest`） | 予約の公開 API は `booking.interfaces.api.RouteReassignment`（仮）。層の規則が拒否したら、置き場所を動かさず人に諮る |
| F-4 | 84-1 の見積りは、輸送要求が予約確定済みなら `ALREADY_BOOKED` で差し替えない | CP-842-3 の決定で、予約確定済みの見積りは経路を差し替え、荷主の承認と状態は残す。見積りの集約に「承認を残す差し替え」を足す |
| F-5 | 追跡は予約確定（DE-07）で開始し、区間は経路設計の公開 API で引く | 84-3 で扱う。84-2 の間は、予約の経路版が追跡の経路版より新しい中間状態が残る（84-3 まで） |

## 確認ポイント（承認が要る判断）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-842-1（決定済み・2026-12-04） | 【進め方・外部連携】予約への伝え方 | **経路設計が DE-34 で予約の公開 API を直接呼ぶ** | 見積りのイベントを予約が購読する（規則の例外が要る） |
| CP-842-2（決定済み・2026-12-04） | 【業務】新しい予約版 | **確定済みの版として作る。** 経路版だけ更新した前の版の写し。確定者は経路設計者、時刻は新しい経路版の確定時刻。予約の状態は変えず、現在の合意は新しい版。前の版は保持する。B-INV-08 に追記する | 変更中の版にして人が確定する（確定する操作が要る） |
| CP-842-3（決定済み・2026-12-04） | 【業務】予約確定済みの見積り | **経路を差し替え、荷主の承認と状態は残す**（予約・見積り・輸送要求が同じ経路版を指す） | 見積りは差し替えず予約だけ更新 |
| CP-842-4（決定済み） | 【業務】差し替えない予約の状態 | **取消済み・配送完了の予約は差し替えない**（理由を結果で返し警告のログを残す）。集荷後（輸送中）の予約は差し替える（未実行の区間だけが変わるため） | 集荷前だけ差し替える |
| CP-842-5（決定済み） | 【外部の操作】push | この承認に push と GitHub への書き込みを含めない | — |

## 計画（承認の後に実行。アウトサイドイン）

- [x] (1) 受入シナリオを先に書いて失敗を確かめる（`booking/route_reassignment.feature`）: 予約確定済みの案件を再設計して確定すると、予約に新しい予約版（経路版 2）が確定済みで足され、前の版は残り現在の合意は新しい版になる。見積りは承認を残して経路版 2 を指す。同じ DE-34 の再配信は何もしない。取消済みの予約は更新しない
- [x] (2) 画面と入口のテスト（WebMvc）: 予約の詳細（営業・荷主）に、現在の合意の経路版（案件番号と版）と予約版の履歴が出ることを確かめる。画面の変更が要るかは、まず現状を確かめて決める
- [x] (3) ドメインのテストを先に書く → 実装: `Booking.reassignRoute`（前の経路版との一致・同じ版の冪等・取消済みと配送完了の拒否・新しい版の追加）、予約の入力ポートと公開 API（`RouteReassignment` とその Request・Receipt・アダプター）。見積りの `replaceRoute` に、承認を残す差し替えを足す
- [x] (4) 保存のテスト（PostgreSQL）→ マッパー: 予約版の行を足す。新しい列・表は足さない見込み（足すなら `ls` で版を確かめ、スキーマ変更として人に諮る）
- [x] (5) 経路設計側で、DE-34 の listener から予約の公開 API を呼ぶ ACL とハンドラー（見積りの差し替えとは別の listener）。見積りの `ALREADY_BOOKED` の拒否を、承認を残す差し替えに変える。`ArchitectureTest`・`PublicApiArchitectureTest`・`LivingGlossaryConsistencyTest`・Checkstyle・SpotBugs（メソッド名に `replace`・`set`・`add` などを使わない）
- [x] (6) 古い記述の検索（決まり 1。「予約確定済みは差し替えない」「ALREADY_BOOKED」）と、ユーザーマニュアル（7 章・8 章）の更新
- [x] (7) 設計文書（domain_model の B-INV-08・イベント一覧・test_strategy）を更新し、状態の行と索引を同じコミットで更新する。フルゲートと `manual:build`。SonarQube は 84-3 の後

見積りは 300 分（実測がなく仮定。内訳: (1)(2) 60、(3) 90、(4) 30、(5) 50、(6) 40、(7) 30）。超えそうなら (6) の一部を 84-3 に送る。

## 検証の結果（2026-12-04）

| 検証 | 結果 |
| :--- | :--- |
| `validating-iteration-plan` | US-08 AC1 の「予約へ割り当てられる」の予約側。UC-08 の予約の更新の手順と B-INV-08 に対応する。受入条件は 84-1 と同じ AC1（予約・追跡は別の Bolt） |
| `validating-design` 軸 A | W13 は終盤・アウトサイドイン。受入シナリオから入る |
| 軸 B | イベント DE-34 は 84-1 で採番済み。予約の新しい公開 API は `booking.interfaces.api`。ドメインの B-INV-08 に追記する |
| 軸 C | Bolt 65-1（予約版の不変）、Bolt 62（予約確定）、84-1（差し替えの契約）を踏襲。予約版は削除も更新もせず足すだけ |

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | 経路設計→予約の依存が層の規則で拒否される | 規則に合わせて置き場所を動かさず、人に諮る（CLAUDE.md） |
| R-2 | 見積りと予約の更新が別のトランザクションで、片方だけ成功する | どちらも冪等で、DE-34 の再配信で揃う。警告のログを残す |
| R-3 | 84-2 の後、84-3 までの間、予約の経路版が追跡より新しい | 84-3 までの中間状態として計画に明記する。同じ週で 84-3 を行う |
| R-4 | 予約版の追加の競合（集約の版） | 楽観ロックの競合は listener を戻して再配信でやり直す。PostgreSQL のテストで確かめる |
| R-5 | 300 分を超える | (6) の一部を 84-3 に送る。計画と索引を直す |

## 完了条件（DoD）

- [x] 予約確定済みの案件の再設計の確定で、予約に新しい予約版（確定済み）が足され、前の版は残り、現在の合意は新しい版になる（受入シナリオ）
- [x] 見積りは承認と状態を残して経路版を差し替える。予約・見積り・輸送要求が同じ経路版を指す
- [x] 前の経路版と一致しない・取消済み・配送完了の予約は更新せず理由が残る。再配信は何もしない
- [x] DE-05 の意味と購読者は変わらない（テスト）
- [x] 古い記述を検索して直した（決まり 1）。ユーザーマニュアルを更新した
- [x] 計画の「状態」の行と索引を、同じコミットで更新した（決まり 6）
- [x] `check`・`documentationTest`・`uiTest` が成功する（`./gradlew spotlessApply check documentationTest uiTest --continue --offline`）。`manual:build` が成功する

## 結果（2026-12-04）

| 項目 | 結果 |
| :--- | :--- |
| 実装 | 予約: `Booking.reassignRoute`（経路版の差し替え前との一致・同じ版の冪等・取消済み・配送完了・変更中の拒否・確定済みの新しい予約版の追加）、入力ポート `RouteReassignmentCommandService`、公開 API `booking.interfaces.api.RouteReassignment`（Request・Receipt・`interfaces.api.internal` のアダプター）、`findByQuotationIdForUpdate`・`saveRouteReassignment`（予約の行を押さえ、予約版の行を足す。スキーマ変更なし）。経路設計: ACL `BookingRouteReassignments` と DE-34 の別 listener `BookingRouteReassignmentEventHandler`、`routing` の許可リストに `booking :: api`。見積り: `replaceBookedRoute`（承認と承認済みの状態を残して経路だけ差し替え、DE-35 は出さない）で `ALREADY_BOOKED` を廃止 |
| 判断 | 変更中（AMENDING）の予約は差し替えない（理由 `BOOKING_UNDER_AMENDMENT` を返し警告のログを残す。計画の範囲外だった既定。人の確認を報告で求める）。新しい予約版の確定者は経路設計者、確定の時刻は新しい経路版の確定時刻 |
| テスト | 受入シナリオ 2 本（`booking/route_reassignment.feature`）、ドメイン `BookingRouteReassignmentTest`、アダプター `RouteReassignmentAdapterTest`（予約・見積り）、`QuotationRouteReplacementTest` 追加 2 本、PostgreSQL `RouteReassignmentPersistenceIntegrationTest` 3 本、WebMvc（予約の詳細に予約版 2・経路版 2・確定時刻） |
| ゲート | `spotlessApply check documentationTest uiTest` 成功（34 分。初回は `ModularityTest` が routing→booking の依存を拒否したので許可リストに足して流し直した）、`manual:build` 成功。SonarQube は 84-3 の後 |
| 学び | 新しいコンテキスト間の依存は ArchUnit だけでなく Spring Modulith の `allowedDependencies` にも要る。計画の段階で `package-info` を確認項目に入れる |
| 残り | 追跡の予定の置き換えは 84-3 |

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-04 | 初版（draft。CP-842-1〜3 は人の回答、CP-842-4・5 は承認待ち） | anthropic/claude-sonnet-5-5 |
| 2026-12-04 | 人の承認（CP-842-4・5 は推奨のまま）を記録した | anthropic/claude-sonnet-5-5 |
| 2026-12-04 | 実装を終え、結果を記録した（報告は承認済み） | anthropic/claude-sonnet-5-5 |
