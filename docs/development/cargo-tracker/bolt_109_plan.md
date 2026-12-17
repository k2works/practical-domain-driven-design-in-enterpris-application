---
type: Plan
title: "Bolt 109 計画 - 監査・予約の変更まわりのテストの穴と小さな整理（#72。レビュー F-6・F-7・F-9・F-12）"
description: "Release 1.1 の締めのレビューの持ち越し（#72）を、振る舞いを変えない Bolt 109-1（F-6・F-7・F-12）と、事実確認から入る Bolt 109-2（F-9）に分けて返済する計画。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-17T10:12:32Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-17T10:12:33Z }
---

# Bolt 109 計画 - 監査・予約の変更まわりのテストの穴と小さな整理（#72。レビュー F-6・F-7・F-9・F-12）

[Release 1.1 の締めのレビュー](../../review/cargo-tracker/r1_1_review_20261216.md)の F-6・F-7・F-9・F-12。返済の Issue は [#72](https://github.com/k2works/practical-domain-driven-design-in-enterpris-application/issues/72)。

**状態**: **承認済み（2026-12-17、human:kakimomokuri。CP-109-1〜4 は推奨のまま）。**

## ゴール

1. 業務の操作の種類を足したときに、監査の記録の種類と版の表示名の足し忘れをテストが捕まえる（F-6）。
2. 取りやめ・見積り・欠落の点検・ページ分割のテストの穴を埋める（F-7）。
3. 小さな整理を、振る舞いを変えずに済ませる（F-12）。
4. F-9: 有人案件の重複を除くキーの形の違いで、実際に重複が起きるかを確かめ、起きるなら直す。

## 分け方

#72 は、振る舞いを変えない作業（F-6・F-7・F-12）と、事実を確かめてから決める作業（F-9）が混ざっている。F-9 は結果によって直す内容が変わるので、別の Bolt に分ける（半日を超えないため）。

| Bolt | 内容 | 振る舞いの変更 |
| :--- | :--- | :--- |
| 109-1 | F-6、F-7（(1)〜(5)）、F-12 | なし（テストと整理） |
| 109-2 | F-9 の事実確認。重複が起きれば直す | 起きる場合のみ（有人案件の起票元のキー） |

## 調べたこと

| 論点 | 事実 |
| :--- | :--- |
| F-9 のキー | `RouteReassignmentRefusalCases.open` は起票元のキーを `ROUTE_REASSIGNMENT_REFUSED:<routingCaseId>:<経路版>:<対象>:<理由>` で作る（`RouteReassignmentRefusalCases.java:63`）。`RouteReassignmentRefusedEventHandler` と `TrackingRouteRedesignEventHandler` は第 1 引数に `event.routingCaseId().toString()`（UUID）を渡す。`TrackingScheduleRestoreService:119-121` だけが `caseNumber` を 2 回渡す |
| F-9 の影響の見立て | 同じ経路設計案件・同じ経路版・同じ理由で、UUID の側と案件番号の側の両方から起票されると、キーが違うので重複を除けない。ただし取りやめの戻しが使う理由は `TARGET_LEGS_UNAVAILABLE` などで、再設計の確定の側の理由（`AMENDMENT_NOT_PENDING` など）と重なるかは、**再現して確かめる**（見立てであって確認していない） |
| F-9 の文面 | 取りやめの戻しは新しい版から古い版へ戻す。`routeVersionNo` に戻す先の版、`previousRouteVersionNo` に現在の版を渡すので、文面「経路版 N を反映できなかった（前の経路版 M のまま）」の向きが、再設計の確定のときと逆に読める |
| F-12 の該当 | `AmendmentCommandService.java:158` の `cargoMoved`、`AuditValueNames.java:136` の `java.util.function.UnaryOperator`、`QuotationCommandService.java:276` の `QuotationStatus.PENDING_APPROVAL.name()`、`Booking.java` の `new Booking(` 11 か所（版を足す形 6 か所は `withVersion` にできるかを (3) で確かめる） |
| F-6 の該当 | `BusinessOperationAuditService` と `AuditValueNames` の `versionLabel`（`default -> "版"` が黙って誤表示する） |

## 確認ポイント（この計画の承認で決めること）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-109-1 | 【進め方】Bolt の分け方 | 109-1（振る舞いを変えない）と 109-2（F-9。事実確認から）に分ける | 1 つにする: 半日を超え、F-9 の結果で計画が変わる |
| CP-109-2 | 【規則】F-6 の守り方 | 単体テストで、`BusinessOperation` の全値が `AuditAction` と `versionLabel` に対応することを確かめる。片方だけ足すとテストが落ちる | `versionLabel` の `default` を例外にする: 実行時に落ちる。画面の表示で業務の操作を巻き戻すのは避けたい |
| CP-109-3 | 【進め方】F-12 のうち `Booking` の版を足す形 | `withVersion` にまとめられる 6 か所だけ寄せる。形が違うものは触らない | すべて書き換える: 振る舞いのリスクが増える |
| CP-109-4 | 【進め方】F-9 の判断の時期 | 109-2 で、再現するテストを先に書き、重複が起きると分かってから直し方を決める（直し方が確認必須のもの＝スキーマ・認可なら、そこで改めて承認を受ける） | 先に UUID に揃える: 事実を確かめない |

画面・スキーマ・認可・マニュアルの変更はない（109-1）。109-2 も、起票元のキーの形（文字列）の変更にとどまる見込み。スキーマは変えない。

## 計画（承認の後に実行）

### Bolt 109-1（F-6・F-7・F-12）

- [ ] (1) F-6: `BusinessOperation` の全値が `AuditAction` と `versionLabel` に対応することを確かめる単体テストを足す（先に、片方を外して落ちることを確かめる）
- [ ] (2) F-7 (1)・(2): `requoteForAmendment` の Conflict の枝（保存しない・DE-03 を出さない・監査を残さない）と、古い版で取りやめたとき追跡へ戻しを頼まないこと（経路が変わった予約）のテストを足す
- [ ] (3) F-7 (3)〜(5): 欠落の点検の往復に `BOOKING_AMENDMENT_CONFIRMED`・`_CANCELLED` と再見積りの `QUOTATION_PRESENTED` を足す。「次の変更を申請できる」のテストの名前と中身を合わせる。ページ分割の同順位の決め手（同じ `requested_at` の 3 行）のテストを足す
- [ ] (4) F-12: Javadoc の取り残し（`cargoMoved`、`LayerArchitectureTest` のポートの数）、`UnaryOperator` の完全修飾名、`PENDING_APPROVAL.name()` の直書き、`AmendmentCommandService` の業務の時刻と監査の時刻、`Booking` の版を足す形を整える。テストが緑のままであることを各整理の後に確かめる
- [ ] (5) 品質ゲート（`spotlessApply check checkstyleTest`）、`okf:check`、計画の結果、台帳（F-6・F-7・F-12 を「直した」）
- [ ] (6) #72 に結果を書く（承認を受けてから）

### Bolt 109-2（F-9）

- [ ] (7) 再現: 同じ経路設計案件・経路版・理由で、取りやめの戻しと再設計の確定の両方から起票したとき、有人案件が 2 件になるかを、失敗するテストで確かめる。起きなければ、起きないことを記録し、キーの形を揃えるだけにするかを人に諮る
- [ ] (8) 重複が起きるなら Green: 起票元のキーの形を揃える。取りやめで新しい版から古い版へ戻すときの文面の向きも、読み違えない形に直す
- [ ] (9) 品質ゲート、`okf:check`、計画の結果、台帳（F-9）、#72 に結果を書く（承認を受けてから）。#72 は、push してマージした後に閉じる

## 見積り（理想時間。実測の根拠のない仮定）

| 作業 | 時間 |
| :--- | ---: |
| (1) F-6 | 30 分 |
| (2) F-7 (1)(2) | 50 分 |
| (3) F-7 (3)〜(5) | 60 分 |
| (4) F-12 | 40 分 |
| (5)(6) 品質ゲートと記録 | 40 分 |
| **109-1 の合計** | **220 分（半日以内）** |
| (7) 再現 | 40 分 |
| (8) 直し | 40 分（重複が起きる場合） |
| (9) 品質ゲートと記録 | 35 分 |
| **109-2 の合計** | **115 分** |

## 整合性の確認

| 観点 | 結果 |
| :--- | :--- |
| ドメインモデル | 不変条件は変えない。109-2 は有人案件の起票元のキーだけ |
| 前の計画（Bolt 107-1・108） | 予約・追跡の拒否を同じ原因で 1 件にまとめた D-199 の Q-3 を保つ |
| BC 独立性・公開 API | 変更なし |
| データモデル・UI・マニュアル | 変更なし |

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | F-12 の整理で振る舞いが変わる | 整理ごとに既存テストを流す。`withVersion` は同じ形の箇所だけ |
| R-2 | F-9 が再現しない（重複は起きない） | 起きないことを記録し、揃えるかを人に諮る（黙って直さない） |
| R-3 | F-6 のテストが、将来の業務の操作の追加で不要に落ちる | 落ちるのが目的（片方だけ足すのを防ぐ）。失敗の文面に足す場所を書く |
