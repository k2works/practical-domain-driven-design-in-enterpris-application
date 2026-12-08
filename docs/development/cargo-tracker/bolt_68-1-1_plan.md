---
type: Plan
title: "Bolt 68-1-1 計画 - 業務の重要操作の監査記録（記録のポートと、見積依頼の審査・見積りの提示）"
description: "US-17 の残りの最初の Bolt。記録の方式（ADR-028）を、審査の承認・差戻しと提示の 3 つの操作で通す。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-08T01:30:45Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-08T01:30:46Z }
---

# Bolt 68-1-1 計画 - 業務の重要操作の監査記録（記録のポートと、見積依頼の審査・見積りの提示）

US-17「監査証跡を照会する」（#30）の残りの最初の Bolt（機能。AC1 の一部）。分け方は[リリース計画](release_plan.md)の「US-17 の残りの分け方」。方式は [ADR-028](../../adr/cargo-tracker/028-business-operation-recorder.md)（提案）。

**状態**: **承認済み（2026-12-08、human:kakimomokuri。CP-68-1-1-1〜3 は推奨のまま）。実行中。**

## ゴール

監査担当者が S-21 で、見積依頼の審査の承認・差戻しと、見積りの提示を、誰が・いつ・どの版にしたかで追える。

## 対象の受入条件

| 受入条件 | この Bolt で満たす範囲 |
| :--- | :--- |
| US-17 AC1（対象と期間の指定で、操作・承認・変更・訂正の主体・時刻・対象・結果を時系列で示す） | 次の 3 つの操作だけ。残りは 68-1-2・68-1-3 |

## 記録する値

| 操作（サービス） | 操作の値（画面の名前） | 対象の種類と ID | 版 | 変更の前後 |
| :--- | :--- | :--- | :--- | :--- |
| 審査の承認（`TransportRequestReviewService.approve`） | `TRANSPORT_REQUEST_APPROVED`（見積依頼の承認） | `TRANSPORT_REQUEST`、業務番号 | 審査した版番号 | 状態のコード |
| 差戻し（同 `sendBack`） | `TRANSPORT_REQUEST_SENT_BACK`（見積依頼の差戻し） | 同上 | 審査した版番号 | 状態のコード |
| 見積りの提示（`QuotationCommandService.present`） | `QUOTATION_PRESENTED`（見積りの提示） | `QUOTATION`、業務番号/見積り番号 | 見積り番号 | 状態のコード |

主体は操作者の利用者と企業（`AuthenticatedActor`）、時刻は業務の判断時刻と同じ値、結果は成功。差戻しの理由や根拠は写しません。

## 確認ポイント（この Bolt の承認で決めること）

US-17 の残りの計画の CP-1〜CP-8 は承認済みです（2026-12-08）。次は、この Bolt の中の細部です。

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-68-1-1-1 | 【アーキテクチャ規則】共有カーネルに置く振る舞いの型 | ADR-019 の「1 つだけ」を、記録の 2 つのポートに改め、ArchUnit の規則を直す | identity の公開 API を呼ぶ（依存が循環するので不可） |
| CP-68-1-1-2 | 【規則】記録漏れの守りの形 | 見積り・経路・予約・追跡の書き込みのコマンド（`@Transactional` の公開メソッド）を、「記録する」「記録しない」の閉じた一覧に載せるテスト。一覧にないメソッドがあると失敗する。「記録する」の振る舞いはサービスのテストが確かめる | ArchUnit で呼び出しを追う: 私的な補助メソッドを経る呼び出しを追えない |
| CP-68-1-1-3 | 【画面・マニュアル】S-21 の範囲の注意書き | 記録する操作を挙げる文に直し、ほかは「まだ記録していない」と書く。マニュアルの監査の節も同じにする | 注意書きを US-17 の締めまで変えない |

## 設計

```plantuml
@startuml
title 業務の重要操作の記録（ADR-028）
interface "BusinessOperationRecorder\n(shared.domain)" as port
class "TransportRequestReviewService\nQuotationCommandService\n(quotation)" as service
class "BusinessOperationRecorderAdapter\n(identity.interfaces.api.internal)" as adapter
class "記録のサービス\n(identity.application.internal)" as writer
class AuditRecord
service --> port : 保存の後に呼ぶ（同じトランザクション）
adapter ..|> port
adapter --> writer
writer --> AuditRecord : 追記
@enduml
```

状態、表と列、画面の遷移は変えないので、状態遷移図・ER 図・画面遷移図は省きます。

## 計画（承認の後に実行）

- [ ] (1) Red→Green: `AuditRecord` の業務の操作の生成（値の検査、結果は成功）
- [ ] (2) Red→Green: 審査のサービス。承認と差戻しの成功で 1 件、拒否・競合・範囲外・対象なしで 0 件（記録の偽物で確かめる）
- [ ] (3) Red→Green: 提示のサービス。同じ観点
- [ ] (4) Red→Green: アダプターと記録のサービス。トランザクションがなければ例外。統合テストで、記録の失敗で業務の変更が戻ること、成功で 1 行増えること（H2 と PostgreSQL）
- [ ] (5) ArchUnit: 共有カーネルの規則の改め（CP-68-1-1-1）、書き手の表の 1 行、書き込みのコマンドの閉じた一覧（CP-68-1-1-2）
- [ ] (6) S-21: 操作の名前 3 つと注意書き。受入シナリオ（`@US-17-AC1`）と画面のシナリオ
- [ ] (7) 文書: ADR-028 の確定、ドメインモデル・バックエンドアーキテクチャ・ADR-019 の該当の記述、非機能要件 AUD-01 の注、マニュアルの監査の節
- [ ] (8) 品質ゲート（`spotlessApply check checkstyleTest`）、画面の層の該当の `uiTest`、`manual:build`、`okf:check`、結果の記録と承認、コミット

## 見積り

| 作業 | 理想時間（仮定。実測の根拠はない） |
| :--- | ---: |
| (1)〜(4) ポートと 3 つの操作 | 120 分 |
| (5)・(6) 規則と画面 | 50 分 |
| (7)・(8) 文書と品質ゲート | 40 分 |
| 合計 | 210 分（半日以内） |

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | サービスの生成の引数が増え、テストの組み立て（`AcceptanceTestConfiguration` など）の直しが広がる | 3 つの操作の 2 サービスに絞る |
| R-2 | 監査の表の障害で業務の操作が止まる | ADR-028 に影響として書いた。失敗は 500 で見え、業務の変更は戻る |
| R-3 | 対象の ID と版の形が、後の欠落の照合（68-2）とずれる | 上の表を契約にし、番号の組み立ては 1 か所にする |

## 完了条件（DoD）

- [ ] 3 つの操作が S-21 に出る受入シナリオが通る
- [ ] 記録の失敗で業務の変更が戻る統合テストが通る
- [ ] 品質ゲートが通った
- [ ] マニュアルを直し、`manual:build` が成功した
- [ ] 状態の行と索引を同じコミットで更新した（決まり 6）
- [ ] push と GitHub の操作は、指示・承認があったときだけ行った（push の後は CI をジョブ単位で読む。決まり 3）

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-08 | 初版（draft。CP-68-1-1-1〜3 は承認待ち） | anthropic/claude-sonnet-5-5 |
| 2026-12-08 | 人の承認（CP-68-1-1-1〜3 は推奨のまま）を記録した | anthropic/claude-sonnet-5-5 |
