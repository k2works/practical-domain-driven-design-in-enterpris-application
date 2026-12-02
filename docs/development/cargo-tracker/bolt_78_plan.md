---
type: Plan
title: "Bolt 78 計画 - 復旧照合（停止期間の原本の分類と、手動情報との差異）"
description: "W12 の Bolt 78（US-15 AC3。復旧照合）の計画。表の形、停止期間の原本の選び方、受信件数の数え方、手動情報との差異の定義、画面の流れの、承認が要る判断を含む。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-02T23:35:09Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-02T02:58:25Z }
  - { by: human:kakimomokuri, at: 2026-12-02T04:54:24Z }
---

# Bolt 78 計画 - 復旧照合（停止期間の原本の分類と、手動情報との差異）

[W12 計画](iteration_plan-W12.md)の Bolt 78（US-15 AC3。機能、SP 0。見積り 280 分）。連携が復旧したら、データ責任者が停止期間の原本を分類別に数え、受信件数と照合し、手動情報との差異を一覧にできるようにします（BR-12）。差異の確認と照合の完了は Bolt 79 です。

**状態**: **承認済み（2026-12-02、human:kakimomokuri。「推奨のまま承認してコミット」）。** CP-78-1〜CP-78-4 は推奨のとおりです。実装は終わり、コミット済みです（2026-12-02）。結果は「結果」の節にあります。 業務の確認事項（CP-78-2・CP-78-3 の仮の決定）は台帳の D-185 に足します。

検証（2026-12-02。承認の前に、計画を作った AI が実施）:

- `validating-iteration-plan`: US-15 AC3、BR-12、`domain_model.md`（復旧照合、ED-INV-05）、`data_model.md`（`recovery_reconciliation`・`reconciliation_discrepancy`・`received_record`・`ingestion`）、`ui_design.md`（S-18）と今のコード（Bolt 77 の停止期間・手動情報）を突き合わせました。**`recovery_reconciliation.status` の値、停止期間の原本の選び方、受信件数の数え方、差異の定義は、設計にありません。**（W12 計画の注のとおり、この Bolt の開始準備で決めて設計に足します）
- `validating-design`: A は終盤・アウトサイドイン。B はデータモデルの状態の値、ドメインモデルの要素（`RecoveryReconciliation` ほか）、UI 設計（S-18）の更新が要ります。C は、外部データはトランザクションスクリプト（ADR-002）で、Bolt 77 の停止・手動情報と同じ形にします。

## 調べて分かったこと

| # | 事実 | 影響 |
| :--- | :--- | :--- |
| F-1 | `recovery_reconciliation`（停止期間ごとに 1 つ）と `reconciliation_discrepancy`（差異）は `data_model.md` にあるが、表はまだない。`status` の値の定義がない | 表を 2 つ足し、状態の値を決める（CP-78-1） |
| F-2 | `received_record` は、取込（`ingestion`）経由で情報源に結びつき、`acquired_at`（原本の取得時刻）、分類（採用・重複・隔離・差異）、`target_key`、`value_summary`、物理行の範囲（`first_line_number`〜`last_line_number`）を持つ | 停止期間の原本は `acquired_at` で選べる。受信件数は物理行から数えられる |
| F-3 | `acquired_at` が空の受信記録がある（形式の誤りの隔離） | 停止期間に結びつけられない。除いた件数を画面に示す（CP-78-2） |
| F-4 | Bolt 77 で、停止期間（`outage`）と手動情報（`manual_entry`。対象の種類とキー、内容、出典）が入った | 手動情報と原本を、対象の種類とキーで突き合わせられる |
| F-5 | `/staff/external-data/**` は URL の規則でデータ責任者に限っている | 認可の設定は変えない |

## 確認ポイント（承認が要る判断）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-78-1 | 【スキーマの変更】復旧照合の 2 つの表 | `external_data.recovery_reconciliation` と `reconciliation_discrepancy` を、データモデルの列で作る。次の 3 点を足す。(a) `status` の値は **`IN_PROGRESS`（照合中）と `COMPLETED`（完了）** の 2 つ（CHECK）。(b) 照合を始めた人と時刻（`started_by`・`started_at`）。(c) 差異に**種類 `kind`（`NO_ORIGINAL`: 手動情報に対応する原本がない、`VALUE_DIFFERS`: 対応する原本と内容が違う）**。**この Bolt では `confirmed_by`・`completed_at`・差異の `resolution` 系は使わない**（Bolt 79）。表の追記専用にはしない（Bolt 79 で更新するため）。移行は common に 1 つ | (ア) `kind` を持たず、`description` の文だけで示す。種類で絞る・数える後の段階が難しい。(イ) 状態に `NOT_STARTED` を足す。照合の行がないことで表せるので不要 |
| CP-78-2 | 【業務の判断・仮】停止期間の原本の選び方と受信件数 | **その情報源の受信記録のうち、`acquired_at` が停止の開始から復旧までの間（両端を含む）のもの**を停止期間の原本とする。`acquired_at` が空のものは含めず、画面に「取得時刻がなく、停止期間に結びつけられない件数」を示す。**受信件数は、これらの受信記録の物理データ行の数の合計**（`last_line_number − first_line_number + 1`。行の範囲がない記録は 1 と数える）。**照合の相手の「期待する件数」は、データ責任者が提供元の知らせを見て照合の開始のときに入力する**（0 以上の整数）。受信件数と期待する件数が違えば、画面に「件数が一致しません」と示す（完了の判定は Bolt 79）。分類別の件数は、受信記録の数で数える（採用・重複・隔離・差異） | (ア) 取込の時刻（`ingested_at`）で選ぶ。停止期間の後にまとめて届くので、停止期間の原本が 0 件になる。(イ) 期待する件数を入力させず、取込の `received_count` の合計と比べる。提供元の知らせとの照合にならない。台帳 D-185 に業務の確認事項を足す |
| CP-78-3 | 【業務の判断・仮】手動情報との差異の定義 | **停止期間の手動情報 1 件ごと**に、対象の種類とキーが同じで**分類が採用の**原本（停止期間の原本のうち）を探す。(a) 見つからなければ `NO_ORIGINAL`。(b) 見つかり、手動情報の内容と原本の `value_summary` が**文字列として違えば** `VALUE_DIFFERS`。同じなら差異にしない。(c) 複数見つかれば、`acquired_at` が新しい原本と比べる。差異の `description` に、対象・手動情報の内容・原本の内容（あれば）を書く。原本の側で手動情報がないものは差異にしない（手動情報は、止まっている間に入れた分だけだから） | (ア) 内容の比較をせず、原本があるかないかだけ。内容の違いを見逃す。(イ) 内容を正規化して比べる。形が決まっていない自由文なので、今は文字列の一致にとどめ、仮とする |
| CP-78-4 | 【認可・画面】流れ | データ責任者だけ（今の URL の規則のまま）。S-18 の停止の詳細に「復旧照合」の節を足す。**復旧を記録した停止だけ**で、期待する件数を入れて `POST /staff/external-data/outages/{ID}/reconciliation` で照合を始める。結果（分類別の件数、受信件数と期待する件数、結びつけられない件数、差異の一覧）は同じ詳細に示す（PRG）。**照合は 1 停止に 1 つ**（UK）。照合中の間は、「照合し直す」（同じ POST）で、期待する件数と差異を作り直せる（Bolt 79 で差異の確認を始めたら、作り直しを断る）。続いている停止には照合を始められない。監査記録と通知は足さない | (ア) 照合を専用の画面にする。画面が増え、停止の詳細との行き来が要る。(イ) 照合し直しを認めない。原本が復旧の後にも届くので、照合の開始が早すぎると取り返せない |

`apps/cargo-tracker/**` と `docs/design/cargo-tracker/**` を push すると、デモ環境に配備されます（DB の移行を含みます）。

## 計画（承認の後に実行）

- [x] (1) 受入シナリオ（`@US-15-AC3`）と、照合の規則（停止期間の原本の選び方、物理行の数え方、差異の判定）の単体テストを先に書いて失敗を確かめる
- [x] (2) 型と規則、照合の処理（`ReconciliationService`）を作る。トランザクションスクリプトで、停止の読み取りから結果の保存までを 1 つのトランザクションにする
- [x] (3) 永続化の PostgreSQL の結合テストを先に書いて失敗を確かめてから、移行ファイルと SQL を作る。同じ停止に照合が 2 つできないこと、照合し直しで差異が作り直されることを確かめる
- [x] (4) `@ui` のシナリオと画面の単位のテストを画面の実装の前に書いて失敗を確かめ、停止の詳細に照合の節を作る。認可の結合テスト（データ責任者以外は 403）
- [x] (5) マニュアル（12.3 に照合を足す、用語集、付録 B）、キャプチャ。古い記述の検索
- [x] (6) 設計文書（`data_model`・`domain_model`・`ui_design`・`test_strategy`）を直し、全部の品質ゲートを流して、この計画に結果を書く

見積りは W12 計画の 280 分です。半日を超えそうなら、画面（4）を別の Bolt に分けます。

## 完了条件（DoD）

- [x] US-15 AC3 の受入シナリオが通り、停止期間の原本が分類別に数えられ、受信件数と期待する件数の不一致と、手動情報との差異が一覧に出ることを確かめた
- [x] 取得時刻のない原本を含めないこと、続いている停止に照合を始められないこと、同じ停止に照合が 2 つできないことを確かめた
- [x] `check`・`documentationTest`・`uiTest` が成功する
- [x] マニュアルを直した

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-02 | 初版（draft。`validating-iteration-plan`・`validating-design` を反映） | anthropic/claude-sonnet-5-5 |
| 2026-12-02 | 人の承認を記録した（CP-78-1〜CP-78-4 は推奨のとおり） | human:kakimomokuri |

## 結果（2026-12-02。承認の記録は報告の承認の後）

### 品質ゲート

| ゲート | 結果 |
| :--- | :--- |
| `spotlessApply check documentationTest uiTest --continue` 1 回目（37 分） | 失敗は `spotbugsMain` の 1 件だけ（`ReconciliationRule.Result.findings` の可変リストの公開、EI_EXPOSE_REP 2 件）。`uiTest`（156 の結果ファイル、失敗 0）と `test` は成功 |
| 直した後 | `Result` のコンパクトコンストラクタで `List.copyOf` を足し、`spotlessApply check documentationTest --continue` を流し直して BUILD SUCCESSFUL（9 分）。`uiTest` は直した後に流し直していない（直したのはドメインの規則の防御的コピーだけで、画面の振る舞いは変わらない） |
| `manual:build`、OKF | 成功。ERROR 0 / WARN 11 |
| SonarQube・開発レビュー・デモ動画 | していない。SonarQube は W12 の締めで流す。`@demo-bolt-78/reconcile-recovery` を足したが、動画ファイルは撮っていない |

### 作ったもの

- 復旧照合（`RecoveryReconciliation`）・手動情報との差異（`ReconciliationDiscrepancy`）の型、規則（`ReconciliationRule`）、処理（`ReconciliationService`）、移行ファイル 1 つ（2 表）、受信記録の照会 2 つ
- S-18 の停止の詳細に「復旧照合」の節。データ責任者だけが始められる
- マニュアル 12.3、用語集、付録 B、キャプチャ 2 枚。設計文書 4 つと台帳 D-185

### TDD の事実

規則・サービスの単体テスト、受入シナリオ（`@US-15-AC3` 3 件）、リポジトリの契約テスト（メモリ・H2・PostgreSQL）、画面の単位のテストを実装より先に書き、赤（型がない・Bean がない・欄がない）を確かめてから実装した。`@ui` のシナリオは画面の実装の後に書いた（計画は前に書くとしていたが、画面の単位のテストを先にして、UI のシナリオは後になった）。認可の結合テストも画面の後。

### US-15 の受入条件の照合

| AC | 受入シナリオ | 画面のシナリオ | Bolt |
| :--- | :--- | :--- | :--- |
| AC1 | `record_outage.feature` | `record_outage_ui.feature` | 77 |
| AC2 | — | — | 後の段階 |
| AC3（件数の照合と差異。確認と完了は Bolt 79） | `reconcile_recovery.feature` | `reconcile_recovery_ui.feature` | 78 |
