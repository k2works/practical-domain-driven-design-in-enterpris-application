---
type: Plan
title: "Bolt 124 計画 - Release 1.2 の締めのレビューの F-1〜F-10 を直す"
description: "Release 1.2 の締めの週全体レビュー（r1_2_review_20261226）の「直す」指摘 F-1〜F-10 を、124-1（マニュアル・キャプチャ・台帳・確認表）と 124-2（テストの穴・規則の 1 本化・小さな整理）に分けて直す。人に諮る J-1〜J-11 は含めない。"
tags: [plan]
status: draft
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-26T03:02:36Z }
---

# Bolt 124 計画 - Release 1.2 の締めのレビューの F-1〜F-10 を直す

根拠: [Release 1.2 の締めの週全体レビュー](../../review/cargo-tracker/r1_2_review_20261226.md)の「直す」指摘 F-1〜F-10。人に諮る J-1〜J-11（366 日の点検の性能、画面の文言の変更、D-204 の公開 API の変更、仮の決定の責任者など）は、この Bolt に含めない。人の判断の後に別の Bolt を切る。

**状態**: 実施済み（2026-12-26。コミットの承認待ち）。確認ポイント CP-124-1〜6 は推奨どおり承認済み。

## ゴール

- マニュアル・キャプチャ・台帳・確認表が、実装と今の仮の決定に合う（F-1〜F-6）。
- テストの穴が埋まり、「承認した変更」の選び方が 1 本になる。画面とプロダクションコードの振る舞いは変えない（F-7〜F-10）。

## 調べたこと（2026-12-26。レビューの指摘のうち、読み取りで確かめたもの）

| 対象 | 事実 |
| :--- | :--- |
| 期間の文言 | 実装は「…31 日までにしてください（対象の種類と ID を指定したときは 366 日まで）」。付録 B と 10.2 の表の ② は旧文言 |
| キャプチャ | `10-audit-records.png` は 8a4c7baaa2 で撮り、ラベルは 7ca003b764 で変わった（順序が逆）。`08-redesign.png` の最後の更新は 2026-12-07 |
| 揚地 | 用語集は「区間ごとの揚げる港」。05:213・07:220・08:229 の範囲の外の例が「揚地や期限など条件そのもの」 |
| `Booking` | `approvedImpact()`（影響のある直近の承認した変更）と `routeAffectingAmendmentRequest()`（経路に影響する直近の承認した変更）が別々に選ぶ |
| 台帳 | D-205 の行は 3 列（ほかは 7 列）。D-199 の行は本決定と仮の決定を併記 |

## 確認ポイント（この計画の承認で決めること）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-124-1 | 【分け方】 | 124-1（F-1〜F-6。文書とキャプチャ）と 124-2（F-7〜F-10。テストと整理）に分ける。それぞれ品質ゲートを流す | 1 つにする（半日を超える） |
| CP-124-2 | 【マニュアル】F-3 の範囲の説明 | 本文を 5.5 に 1 か所だけ置き、7.5・8.4 はリンクにする。例は「目的地や希望到着期限など、見積依頼の条件そのもの」に直す。`user_story.md:281` も合わせる | 3 か所に残して文言だけ直す |
| CP-124-3 | 【キャプチャ】F-2 の撮り方 | 既存のシナリオで「予約の変更による再設計の案件」を開いた画面を撮るステップを足す（既存のステップ `画面の上から N px` のような形）。`manualScreenshots` で撮り直し、ほかの PNG は `git checkout` で戻す | 手で撮る |
| CP-124-4 | 【テスト先行】F-9 | 先に失敗するテストを書く（経路の変更を済ませた後に料金だけの変更を承認する）。再現しなければ、構造の整理（`latestApprovedChange()` への 1 本化）だけを、テストで振る舞いを固定して行う | 再現を確かめずに直す |
| CP-124-5 | 【構造・新規ファイル】F-10 | 荷主の申請のカードを `th:fragment` にまとめる（新規ファイル 1）。`AmendmentRequestNote` を routing の `domain.model.valueobjects` に移す。D-205 の上限値（31・366）を `AuditTrailQueryService` が公開して、画面側が使う。振る舞い・文言は変えない | 重複のまま残す |
| CP-124-6 | 【除外】J-1〜J-11 | この Bolt では扱わない。人の判断（推奨は J の表のとおり）の後に、Bolt 125 以降で扱う | 一部を入れる |

## 計画（承認の後に実行）

### Bolt 124-1（文書・キャプチャ。F-1〜F-6）

- [x] (1) 付録 B と 10.2 の期間の文を実装の文に合わせ、`10-audit-records.png` を撮り直す（F-1）
- [x] (2) 8.2 と 8.4 の表を直し、`08-redesign.png` を撮り直す（F-2。CP-124-3）
- [x] (3) 範囲の説明を 5.5 に寄せ、例を直す。08:229 の太字、句点の後の半角スペース（F-3。CP-124-2）
- [x] (4) 台帳の D-205・D-199 の行を型に揃える（F-4）
- [x] (5) `accessibility_check.md` の範囲・確認の記録・更新履歴・空行・記入の経緯（F-5）
- [x] (6) マニュアルの細かい直し（7.6 の画面の説明と手順、7.3 の表、5.4 のリンク、7 章の表、7.5 の重複、用語集の「再設計要」、取りやめのエラー文の読点と付録 B）（F-6）
- [x] (7) 品質ゲート（`uiTest` を含む）、`okf:check`、mkdocs のリンクの確認、結果の記録

### Bolt 124-2（テストと整理。F-7〜F-10）

- [x] (8) F-7 のテストを足す。足したテストが、今のコードで赤になるものは、赤を確かめてから直す（F-9 を含む。CP-124-4）
- [x] (9) `InMemoryBookingRepository` の並びと状態を SQL に合わせる（F-8）
- [x] (10) `Booking` の「承認した変更」を `latestApprovedChange()` に 1 本化する（F-9）
- [x] (11) 小さな整理（F-10。CP-124-5）
- [x] (12) 品質ゲート、`okf:check`、結果の記録

## 見積り（仮定）

| 手順 | 時間 |
| :--- | ---: |
| 124-1: (1)〜(6) | 150 分 |
| 124-1: (7) | 50 分 |
| 124-2: (8) | 90 分 |
| 124-2: (9)〜(11) | 80 分 |
| 124-2: (12) | 50 分 |
| 合計 | 約 7 時間（124-1 が約 3.5 時間、124-2 が約 3.5 時間） |

## 完了条件

- F-1〜F-10 が直り、レビュー文書の表に「直した」記録が付く。
- 画面とプロダクションコードの振る舞いが変わらない（F-9 の直しを除く。テストで固定）。
- 各 Bolt の品質ゲートと `okf:check` が通る。push と GitHub の操作は、承認があったときだけ行う。

## 上流との整合

| 対象 | 確認 |
| :--- | :--- |
| 台帳 | D-199〜D-205 の内容は変えない（行の形だけ揃える） |
| 前の Bolt | Bolt 120〜123 の振る舞いを保つ |
| 人に諮る J-1〜J-11 | 含めない（CP-124-6） |

## リスク

| リスク | 対策 |
| :--- | :--- |
| キャプチャの撮り直しで、ほかの PNG が日時の違いで変わる | 意図した 2 枚以外は `git checkout` で戻す |
| F-9 の整理で、予約の振る舞いが変わる | 先にテストで固定する（CP-124-4） |
| F-10 の型の移動が ArchUnit の規則に当たる | `LayerArchitectureTest` と `PublicApiArchitectureTest` を先に流す |

## 実施の記録（2026-12-26）

| 手順 | 結果 |
| :--- | :--- |
| (1)〜(6) | 付録 B・10.2 の期間の文、5.5・7.5・8.4 の範囲の説明（5.5 に 1 か所、7.5・8.4 はリンク）、7.3・7.6・8.2・8.4 の画面の表、用語集の「再設計要」、`user_story.md:281`、台帳の D-199・D-205 の行、`accessibility_check.md`、取りやめのエラー文（コードと付録 B）を直した。キャプチャは `10-audit-records.png` を撮り直し、`08-redesign-amendment.png`（予約の変更による再設計の案件の画面）を足した。ほかの 94 枚は `git checkout` で戻した。`08-redesign.png` は、期限超過などによる再設計要の画面なので、そのまま残した（計画の「撮り直す」を「別の画面を足す」に変えた） |
| (8) | `BookingApprovedChangeTest`（7 件。うち F-9 の 1 件は先に赤を確かめた）、`RoutingAmendmentNoticeQueryServiceTest`（再設計の版の枝）、`AwaitingApprovalQuotationQueryAdapterTest`（企業の絞り込み・最大の番号）、`AmendmentApprovalLinkQueryServiceTest`（企業・空・料金対応済み）、`AuditTrailQueryServiceTest`（ID だけ・空白の ID の 32 日）、`BusinessOperationAuditCoverageTest`（ラムダの呼び出し）、`AuditCompletenessRoundTripIntegrationTest`（`outcomeOf` と根拠の SQL の一致）、`DecideAmendmentUiSteps`（状況の先頭一致）、D-204 のシナリオ（有人案件）を足した |
| (9) | `InMemoryBookingRepository` の並び（承認待ち**または変更中**を先）と状態の列を SQL に合わせ、`InMemoryBookingRepositoryTest` を足した |
| (10) | `Booking.latestApprovedChange()` に「承認した変更」の選び方を 1 本化した。`routeAffectingAmendmentRequest()` と `approvedImpact()` はこれから導く |
| (11) | 荷主の申請のカードを `th:fragment`（新規 `amendment-request.html`）に、`AmendmentRequestNote` を `routing.domain.model.valueobjects` に移し、D-205 の上限（31・366）を `AuditTrailQueryService` の定数にして画面の文言が使う。Javadoc の位置、空行、インデント、確認の値の定数、メソッド参照を直した |
| (12) | `spotlessApply check checkstyleTest uiTest` が BUILD SUCCESSFUL（48 分 51 秒）。`okf:check` は ERROR 0 |

人に諮る J-1〜J-11 には手を付けていない（CP-124-6）。
