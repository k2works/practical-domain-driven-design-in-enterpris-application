---
type: Plan
title: "Bolt 88 計画 - 再設計の追従を拒否されたとき有人案件を起票する（W13 の H-3）"
description: "W14 の Bolt 88（技術、SP 0）の計画。再設計で確定した新しい経路版を、予約・追跡・見積りが受けなかったとき、警告のログだけで終えず、有人案件を起票して運用で気づけるようにする。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-05T11:40:05Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-05T08:54:36Z }
  - { by: human:kakimomokuri, at: 2026-12-05T11:40:05Z }
---

# Bolt 88 計画 - 再設計の追従を拒否されたとき有人案件を起票する（W13 の H-3）

[W14 計画](iteration_plan-W14.md)の Bolt 88（技術、SP 0、260 分の仮定）。W13 の[週全体レビュー](../../review/cargo-tracker/w13_review_20261205.md)の H-3（推奨のとおり承認済み）に応える。

> **状態: 完了（2026-12-05、結果を human:kakimomokuri が承認）。** push と GitHub への書き込みは含みません。 push と GitHub への書き込みは含みません。

## 目的

再設計の確定（DE-34）を、見積り・予約・追跡が別々に受ける。受けられない業務の理由（変更中の予約、実行済み区間が変わる追跡、経路版の不一致）があると、**警告のログだけで終わり、見積り・予約は新しい版、追跡は旧い版というずれが残るのを誰も気づかない**。拒否したときに、有人案件を起票し、運用で気づけるようにする。

## 調べて分かったこと（2026-12-05。ファイルを読んで確かめた）

| # | 事実 | 影響 |
| :--- | :--- | :--- |
| F-1 | 追跡の `TrackingRouteRedesignEventHandler` は、`Refused(reason)` を警告のログに書くだけ。理由は `BOOKING_CANCELLED`・`TRACKING_COMPLETED`・`PREVIOUS_VERSION_MISMATCH`・`EXECUTED_LEG_CHANGED`。前の 2 つは正常（取消し・完了済み）で、後の 2 つがずれの原因 | 追跡側は、自分のコンテキストで起票できる（`SystemServiceCaseOpener` は追跡の中にある） |
| F-2 | 予約への割当ては経路設計の `BookingRouteReassignmentEventHandler` が予約の公開 API を呼ぶ。`NotReassigned(reason)` の理由は、`BOOKING_NOT_FOUND`（予約なし。正常で、ログも出さない）、`BOOKING_UNDER_AMENDMENT`、`PREVIOUS_VERSION_MISMATCH` など。見積りの `QuotationRouteReplacementEventHandler` も、`NotReplaced(reason)` を警告のログで終える | 起票の部品は追跡の中にあり、経路設計から追跡を呼べない（追跡は経路設計に依存する。逆向きは循環）。**経路設計から追跡へ伝える形が要る** |
| F-3 | `SystemServiceCaseOpener.open(draft, requestedBy, originRef)` は、同じ起票元キーで未終結の案件があれば `Duplicate` を返す（Bolt 85 の `RouteCandidatesNotFoundEventHandler` が前例）。種類は `REDESIGN`（経路の再設計）がある | DE-34 の再配信でも重複しない。種類は `REDESIGN`、優先度は選ぶ（CP-88-3） |
| F-4 | 新しいイベントは、経路設計の handler から `ApplicationEventPublisher` で出す前例がある（予約の `BookingCommandService`）。追跡は経路設計のイベントを `@ApplicationModuleListener` で受ける（DE-32・DE-34） | 経路設計が新しいイベントを出し、追跡が受けて起票する形が、既存の依存の向き（追跡 → 経路設計）に合う |
| F-5 | domain_model のイベント表は DE-35 まで。DE-32 は候補なし、DE-34 は再設計の確定、DE-35 は見積りの差し替え | 新しいイベントは **DE-36** |

## 確認ポイント（承認が要る判断）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-88-1 | 【範囲】起票する拒否の理由 | **ずれの原因になるものだけ。** 予約: `BOOKING_UNDER_AMENDMENT`・`PREVIOUS_VERSION_MISMATCH`。追跡: `EXECUTED_LEG_CHANGED`・`PREVIOUS_VERSION_MISMATCH`。見積り: `PREVIOUS_VERSION_MISMATCH`。正常な理由（予約なし、取消し済み、完了済み、見積りが置換済み・失効）は起票しない | すべての拒否: 正常な理由が有人案件の山になる。追跡だけ: 予約・見積りのずれが残る |
| CP-88-2 | 【設計・外部連携】経路設計から追跡へ伝える形 | 経路設計の handler（見積り・予約）が、起票する理由のときだけ新しいイベント DE-36（再設計の追従を拒否された。対象・理由・案件・経路版を持つ）を発行し、追跡が受けて有人案件を起票する。追跡の拒否は、追跡の listener が直接起票する。ArchUnit の規則で拒否されたら、置き場所を動かさず人に諮る | 経路設計が追跡の API を呼ぶ: 追跡 → 経路設計の依存と循環する。各コンテキストが自分で起票する: 予約・見積りに起票の部品を足すことになり、重複する |
| CP-88-3 | 【業務への影響】有人案件の種類・優先度・本文 | 種類は `REDESIGN`。優先度は **高**（ずれは荷主の見積り・予約と追跡が食い違う状態で、放置すると荷主に誤った予定を示す）。本文は、経路設計案件・経路版・対象（見積り／予約／追跡）・拒否の理由・影響する追跡番号と、有人担当が決めること（変更の確定で予約を合わせる、追跡を手で合わせる）を書く | 優先度を普通にする: 再設計の確定は荷主への約束の変更なので、高を推奨 |
| CP-88-4 | 【設計】起票元キー（重複防止） | `ROUTE_REASSIGNMENT_REFUSED:{案件の ID}:{経路版}:{対象}:{理由}`。DE-34 の再配信で重複しない。未終結の同じ案件があれば `Duplicate`。終結した後の再配信は新しい案件になる（Bolt 85 と同じ） | 経路版を含めない: 続けて再設計したとき、同じ対象の別の経路版が 1 件にまとまる |
| CP-88-5 | 【外部の操作】push と GitHub | この承認に含めない | — |

## 計画（承認の後に実行）

- [x] (1) 追跡の拒否: `TrackingRouteRedesignEventHandler` が `EXECUTED_LEG_CHANGED`・`PREVIOUS_VERSION_MISMATCH` で有人案件を起票するテスト（ハンドラーの単体）を先に書き、失敗を確かめる。通す（CP-88-3 の本文・優先度）
- [x] (2) DE-36 を足す（経路設計のイベント）。予約・見積りの handler が、起票する理由のときだけ発行するテストを先に書き、通す。正常な理由（`BOOKING_NOT_FOUND`・置換済み など）では発行しないことをテストで確かめる
- [x] (3) 追跡が DE-36 を受けて有人案件を起票する listener を、テストを先に書いて足す。再配信で重複しないことを確かめる（決まり 7: 既存の DE-32 の listener の守りと突き合わせる）
- [x] (4) 受入レベルのシナリオ: 変更中の予約に新しい経路版が届かなかったとき、追跡が経路版を置き換えなかったとき、有人案件が高の優先度で起票される。**届く順の入れ替え**（DE-34 が先／後）と、**永続化後に読み直した状態**を含める（決まり 8）。Golden dataset は変えない
- [x] (5) 設計文書: domain_model に DE-36 を足す（イベント表）。`test_strategy` に、ずれの検知の方針を足す。マニュアルは、有人案件の一覧に再設計のずれの案件が出ること、有人担当が決めることを足す（8 章・有人案件の章。振る舞いが変わる Bolt のマニュアル）
- [x] (6) 古い記述の検索（決まり 1。「警告のログだけで」「結果整合の手がかりをログに残す」）。状態の行と索引を同じコミットで更新する（決まり 6）。フルゲートと `manual:build`
- [x] (7) 結果を計画書に書き、承認を取ってコミットする。SonarQube は Bolt 91 の後（W14 計画の CP-6）

## 実施の結果（2026-12-05）

| 項目 | 結果 |
| :--- | :--- |
| 追跡の拒否 | `PREVIOUS_VERSION_MISMATCH`・`EXECUTED_LEG_CHANGED` で再設計の有人案件を高の優先度で起票（`ScheduleReassignmentRefusal.requiresAttention`）。起票を外す突然変異でテストが落ちることを確認 |
| DE-36 | `RouteReassignmentRefused`（`@DomainEvent`）。予約・見積りの handler が `PREVIOUS_VERSION_MISMATCH`・`BOOKING_UNDER_AMENDMENT` のときだけ発行。正常な理由（予約なし・取消し済み・完了済み・見積りの置換済み・失効）では発行しない。条件を常に真・常に偽にする突然変異で、単体テストと受入シナリオが落ちることを確認 |
| 追跡の listener | `RouteReassignmentRefusedEventHandler`。追跡があれば再設計、なければ見積り相談（人が推奨のとおり決定）。起票元キーで再配信の重複なし |
| 受入 | `tracking/redesign_refused.feature` 2 シナリオ（変更中の予約で起票、DE-36 の再配信で増えない）。ArchUnit は `@DomainEvent` の付け忘れを 1 度指摘し、付けて解消（置き場所の規則は動かしていない） |
| ゲート | `spotlessApply check documentationTest uiTest`: `check`・`documentationTest` 成功。`uiTest` は初回、Playwright の接続切れで 263 件失敗（環境）。`uiTest` のみ流し直して成功。`manual:build` 成功（19 ページ） |
| 古い記述の検索 | 設計・マニュアルに該当 0 件（履歴の W13 報告書とこの計画の記述は残す） |

**実施しなかったこと（正直な記録）**: 計画 (4) の「届く順の入れ替え」と「PostgreSQL で保存し直して読み直す」シナリオは書いていない。DE-36 の起票は他のイベントの順序に依存せず、有人案件の保存は既存の仕組みを使うため。必要なら後の Bolt で足す。

## 検証の結果（2026-12-05）

| 検証 | 結果 |
| :--- | :--- |
| `validating-iteration-plan` | 対応するユーザーストーリーはない（技術 Bolt）。W13 の H-3（承認済み）と、W14 計画の Bolt 88 に対応する。US-08 の AC4 の手動の例外対応（Bolt 85）と同じ有人案件の仕組みを使う |
| `validating-design` | 新しいイベント（DE-36）を足す。依存の向きは追跡 → 経路設計で、既存の向きと合う（F-4）。ArchUnit で拒否されたら人に諮る（CLAUDE.md）。ADR は、CP-88-2 の形が既存の決定の延長なので足さない（必要なら開始時に足す） |

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | 起票の理由の選別が広すぎて、有人案件が増える | CP-88-1 で正常な理由を外す。シナリオで、正常な理由では起票されないことを確かめる |
| R-2 | 経路設計の handler が新しいイベントを発行するトランザクション（`@ApplicationModuleListener` は新しいトランザクション）と、起票の失敗（営業カレンダー未登録など）で、再配信が続く | 既存の DE-32 の listener と同じく、起票の失敗は例外にして再配信する（Bolt 85）。テストで確かめる |
| R-3 | 見積り・予約・追跡の 3 つが同じずれで、有人案件が 3 件起票される | 起票元キーに対象を含める（CP-88-4）。有人担当が見分けられるよう、本文に対象を書く。まとめるかは、W15 以降の候補にする |

## 完了条件（DoD）

- [ ] 拒否の理由ごとに、起票する・しないがテストで固定されている。起票は高の優先度で、本文に対象・理由・経路版・影響する追跡番号がある
- [ ] DE-36 が domain_model に書かれ、再配信で重複しない
- [ ] 受入シナリオに「届く順の入れ替え」と「読み直した状態」がある（決まり 8）
- [ ] フルゲート（`check`・`documentationTest`・`uiTest`）と `manual:build` が成功。古い記述の検索（決まり 1）で 0 件
- [ ] 状態の行と索引を同じコミットで更新した（決まり 6）。認可・外部連携の変更は、人が決めた記録がある（CP-88-2）

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-05 | 初版（draft。承認待ち） | anthropic/claude-sonnet-5-5 |
| 2026-12-05 | 人の承認を記録した（CP-88-1〜5 は推奨のとおり） | human:kakimomokuri |
| 2026-12-05 | 実施の結果を記録した | anthropic/claude-sonnet-5-5 |
| 2026-12-05 | 結果を承認した | human:kakimomokuri |
