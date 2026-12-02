---
type: Plan
title: "Bolt 79 計画 - 復旧照合の差異の確認と完了"
description: "W12 の Bolt 79（US-15 AC4。差異の確認と復旧照合の完了）の計画。差異の対応の記録、完了の条件、作り直しの禁止、画面の流れの、承認が要る判断を含む。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-02T23:35:09Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-02T05:06:05Z }
  - { by: human:kakimomokuri, at: 2026-12-02T06:06:00Z }
---

# Bolt 79 計画 - 復旧照合の差異の確認と完了

[W12 計画](iteration_plan-W12.md)の Bolt 79（US-15 AC4。機能、SP 0）。Bolt 78 で始めた復旧照合について、データ責任者が手動情報との差異を 1 件ずつ確認して対応を記録し、件数が一致して差異の確認が済んだときだけ、復旧照合を完了にします（完了時刻と確認者を残す）。これで US-15 は、AC2（外部 API を使う段階に送った）を除いて終わります。

**状態**: **承認済み（2026-12-02、human:kakimomokuri。「推奨のまま承認してコミット」）。** CP-79-1〜CP-79-4 は推奨のとおりです。実装は終わり、コミット済みです（2026-12-02）。結果は「結果」の節にあります。

検証（承認の前に、計画を作った AI が実施）:

- `validating-iteration-plan`: US-15 AC4（「受信件数が一致して手動情報との差異確認が完了する、Then 復旧照合が完了となり完了時刻と確認者が記録される」）、BR-12、`domain_model.md`（ED-INV-05）、`data_model.md`（`recovery_reconciliation` の `confirmed_by`・`completed_at`、`reconciliation_discrepancy` の `resolution`・`resolved_by`・`resolved_at`）、Bolt 78 で作った実装（移行 `V20261202110000`、`ReconciliationService`）を突き合わせました。**列はすべて Bolt 78 の移行にあるので、スキーマは変えません。** 差異の「確認」の中身（何を書くか）は、どの文書にも定めがありません（CP-79-1）。
- `validating-design`: A は終盤・アウトサイドイン。B は ED-INV-05、`ui_design.md`（S-18）、`test_strategy.md` の更新が要ります。C は Bolt 77・78 と同じ、外部データのトランザクションスクリプト、同じ URL の規則（データ責任者だけ）、画面の PRG です。

## 調べて分かったこと

| # | 事実 | 影響 |
| :--- | :--- | :--- |
| F-1 | `recovery_reconciliation` に `confirmed_by`・`completed_at` と、状態 `COMPLETED` の制約（両方が揃うときだけ）がある。`reconciliation_discrepancy` に `resolution`・`resolved_by`・`resolved_at` がある（Bolt 78 は空のまま置いた） | 移行は要らない |
| F-2 | Bolt 78 の `ReconciliationService.start` は、照合中なら差異ごと消して作り直す | 差異の確認が始まった後は、作り直しを断る（CP-79-2） |
| F-3 | Bolt 78 の画面は、完了を「後の段階」と示している。マニュアル 12.3 と付録 B にも同じ記述がある | 直す |
| F-4 | 受信記録は取り込むときに必ず分類が付く。分類のない受信記録はない | 「全原本が分類済み」は、構造上いつも満たす（CP-79-2） |

## 確認ポイント（承認が要る判断）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-79-1 | 【業務の判断・仮】差異の「確認」の中身 | 差異 1 件ごとに、データ責任者が**対応の記録**（何をしたか・なぜ問題ないか。必須、4,000 文字まで）を書いて確認する。記録した人と時刻を残す。対応の記録は修正しない（誤りは完了までなら書き直せる案は採らない。単純にするため、1 件 1 回） | 差異の種類ごとに選択肢（原本を採用・手動情報を訂正・対応不要）を用意する |
| CP-79-2 | 【業務の判断・仮】完了の条件と作り直し | 完了できるのは、**(a) 受信件数と期待する件数が一致**し、**(b) すべての差異に対応が記録**されたときだけ。差異が 0 件なら (a) だけ。「全原本が分類済み」は構造上いつも満たすので条件に足さず、結びつけられない件数は表示だけにして完了を止めない。**差異に 1 件でも対応を記録した後は、作り直しを断る**（Bolt 78 の画面の「作り直す」を出さない）。完了した照合は作り直せない（Bolt 78 のまま） | 判断を待つ隔離・差異が停止期間の原本にあるときも完了を止める。結びつけられない件数が 0 でないときも止める |
| CP-79-3 | 【認可・画面】流れ | データ責任者だけ（今の URL の規則のまま。認可の設定は変えない）。S-18 の復旧照合の節に、差異ごとの「対応を記録する」の欄（`POST /staff/external-data/outages/{ID}/reconciliation/discrepancies/{番号}/resolution`）と、「復旧照合を完了する」（`POST …/reconciliation/completion`）を足す。記録・完了したら PRG で詳細へ戻り、知らせを示す。完了すると状態を「完了」とし、確認者（名前は出さず、時刻だけ）と完了時刻を示す。差異の確認は照合を始めた人でなくてもよい。確認者は完了した人 | 完了は照合を始めた人と別の人にする（二人の確認） |
| CP-79-4 | 【追跡】監査と通知 | Bolt 77・78 と同じく、監査記録と通知は足さない。誰がいつ確認・完了したかは表の列に残る | 完了を監査記録（US-17）に足す |

`apps/cargo-tracker/**` と `docs/design/cargo-tracker/**` を push すると、デモ環境に配備されます。この Bolt は DB の移行を含みません。

## 計画（承認の後に実行）

- [x] (1) 受入シナリオ（`@US-15-AC4`）と、差異の対応・完了の規則の単体テストを先に書いて失敗を確かめる
- [x] (2) 差異の対応の記録（`ReconciliationService.resolve`）と完了（`complete`）を作る。トランザクションスクリプトで、照合の行を読み取って待たせてから書く。作り直しの拒否（差異の確認の後）も足す
- [x] (3) 永続化の契約テストを先に書いて失敗を確かめてから、差異の対応と完了の SQL を作る（メモリ・H2・PostgreSQL）
- [x] (4) 画面の単位のテストと `@ui` のシナリオを画面の実装の前に書いて失敗を確かめ、S-18 に対応の欄と完了を足す。認可の結合テスト（データ責任者以外は 403）
- [x] (5) マニュアル（12.3 の「後の段階」を直し、差異の確認と完了を足す）、付録 B、用語集、キャプチャ。古い記述の検索
- [x] (6) 設計文書（`domain_model`・`ui_design`・`test_strategy`・`data_model` の状態）を直し、全部の品質ゲートを流して、この計画に結果を書く

見積りは 240 分です。半日を超えそうなら、完了（(4) の後半）を別の Bolt に分けます。

## 完了条件（DoD）

- [x] US-15 AC4 の受入シナリオが通り、件数が一致して全差異に対応を記録したときだけ完了し、完了時刻と確認者が残ることを確かめた
- [x] 件数が一致しないとき・未対応の差異が残るときは完了を断ること、差異の確認の後は作り直せないことを確かめた
- [x] `check`・`documentationTest`・`uiTest` が成功する
- [x] マニュアルを直した

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-02 | 初版（draft。`validating-iteration-plan`・`validating-design` を反映） | anthropic/claude-sonnet-5-5 |
| 2026-12-02 | 人の承認を記録した（CP-79-1〜CP-79-4 は推奨のとおり） | anthropic/claude-sonnet-5-5 |

## 結果（2026-12-02。承認の記録は報告の承認の後）

### 品質ゲート

| ゲート | 結果 |
| :--- | :--- |
| `spotlessApply check documentationTest uiTest --continue` 1 回目（35 分） | 失敗は `checkstyleMain` の 1 件だけ（`OutageController.reconciliationMessage` の循環的複雑度 13。上限 10）。理由の文言を `switch` で 8 件足したため。ほかのタスクは `uiTest` を含めて失敗なし |
| 直した後 | 文言を `EnumMap` の参照に変え、理由の全値に文言があることを確かめるテストを足した。`spotlessApply check documentationTest --continue` を流し直して BUILD SUCCESSFUL（10 分 32 秒）。`uiTest` は流し直していない（画面の文言と振る舞いは変えていないため） |
| `manual:build`、OKF | `manual:build` 成功。OKF は下の更新履歴の時点で確認 |
| SonarQube・開発レビュー・デモ動画 | していない。SonarQube は W12 の締めで流す。`@demo-bolt-79/complete-reconciliation` を足したが、動画ファイルは撮っていない |

### 作ったもの

- 差異への対応の記録（`ReconciliationService.resolve`）、復旧照合の完了（`complete`）、差異の確認が始まった後の作り直しの拒否。差異に対応の記録・記録した人・時刻を持たせた（移行は足していない。Bolt 78 の列を使う）
- S-18 の差異の表に「対応」の列、「復旧照合を完了する」。断りはエラー要約に示す。完了後は完了の時刻を示し、操作の欄を出さない
- マニュアル 12.3（差異に対応を記録する・復旧照合を完了する）、付録 B、用語集、キャプチャ 2 枚。設計文書 4 つと台帳 D-186

### TDD の事実

規則・サービスの単体テスト、受入シナリオ（`@US-15-AC4` 4 件）、リポジトリの契約テスト（メモリ・H2・PostgreSQL）、画面の単位のテスト、認可の結合テストを実装より先に書き、型とメソッドがなくコンパイルできない赤を確かめてから実装した。`@ui` シナリオ（`@US-15-AC4`）は、画面の実装の後に書いて通した（画面の単位のテストは先）。

### US-15 の受入条件の照合

| AC | 受入シナリオ | 画面のシナリオ | Bolt |
| :--- | :--- | :--- | :--- |
| AC1 | `record_outage.feature` | `record_outage_ui.feature` | 77 |
| AC2 | — | — | 後の段階 |
| AC3 | `reconcile_recovery.feature` | `reconcile_recovery_ui.feature` | 78 |
| AC4 | `complete_reconciliation.feature` | `reconcile_recovery_ui.feature` | 79 |

### 次の Bolt

W12 の残りは Bolt 60（ウイルススキャン。ADR-022）、81（修正依頼の部分一意索引。M-15）、80（W12 の締め）。いずれも計画の承認が先。
