---
type: Plan
title: "Bolt 102 計画 - 範囲外の試行の監査記録を書く部品を 1 つにする（W6 レビュー M-4）"
description: "トランザクションの外で、別のトランザクションに監査記録を書く 3 か所を 1 つの部品に寄せる内部の整理。画面・スキーマ・認可は変えない。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-15T10:30:35Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-15T09:56:18Z }
  - { by: human:kakimomokuri, at: 2026-12-15T10:30:36Z }
---

# Bolt 102 計画 - 範囲外の試行の監査記録を書く部品を 1 つにする（W6 レビュー M-4）

#54（内部の返済）の W6 横断レビュー M-4「トランザクションの外で監査記録を書く 3 か所を 1 つの部品にする」を扱う Bolt（技術。内部の整理）。レビューの方針は「写しを許す規律は保ち、部品に寄せるのは同じ手順が 3 つになったもの（M-4）から」（[W6 横断レビュー](../../review/cargo-tracker/w6_review_20261102.md)の論点 1）。

**状態**: **承認済み（2026-12-15、human:kakimomokuri。CP-102-1〜3 は推奨のまま）。**完了（2026-12-15。結果の確認、コミット、#54 へのコメントを human:kakimomokuri が承認）。****

## ゴール

範囲外の試行の監査記録を書く手順（外側のトランザクションがあれば例外にし、自分のトランザクションで追記する）が 1 か所にあり、3 つのサービスはその部品を呼ぶだけになる。外から見える振る舞い（画面、記録の中身、記録が残る条件）は変わらない。

## 調べたこと（計画の根拠）

| 確認 | 結果 |
| :--- | :--- |
| 同じ手順の場所 | 3 か所。`AdministrationScopeDenialService.recordDenied`、`AssignedScopeDenialService.recordDenied`、`UserRegistrationService.recordOutOfScope`。どれも「外側のトランザクションがあれば `IllegalStateException`、なければ `TransactionTemplate` で `auditRecords.append(AuditRecord.…)`」。例外の文言と記録の種類だけが違う |
| 同じ形に見える別の 2 か所 | `PasswordResetCompletionService.complete`、`TotpReEnrollmentService.complete` も「外側のトランザクションの中では呼べない」と例外にするが、理由は「確定の後に session を失効させるため」で、監査記録を別のトランザクションに書く手順ではない。**この Bolt では触らない**（寄せると別の理由の守りを 1 つの部品に混ぜる） |
| #53 の「監査記録の UPDATE・DELETE を DB の権限で止める」 | 実装済み。`identity.audit_record` に `[append-only]` の印があり、`afterMigrate__grant_app_user.sql` が剥奪し、`AppendOnlyGrantIntegrationTest` が検査する。残りは、ステージングで `db:grants:verify` を実行する人の作業で、#53 に残す。この Bolt の範囲ではない |

## 確認ポイント（この Bolt の承認で決めること）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-102-1 | 【設計】部品の置き場所と形 | `identity.application.internal.commandservices` に、記録を 1 件渡すと「外側のトランザクションがないことを確かめ、自分のトランザクションで追記する」部品を置く。呼ぶ側が `AuditRecord` を作って渡す。例外の文言は部品の 1 つにし、操作の名前を引数で受け取らない（どの呼び出しでも意味が通る文にする） | 呼ぶ側ごとの文言を引数で渡す: 文言の写しが残る。共有カーネルのポートにする: 他のコンテキストから呼ばれないので広すぎる |
| CP-102-2 | 【規則】`PasswordResetCompletionService`・`TotpReEnrollmentService` の守りを寄せるか | 寄せない（上の表のとおり理由が違う）。#54 に「別の理由の守りなので寄せない」と書く | 「外側のトランザクションの中では呼べない」の確認だけを共通にする: 例外の理由の文が別なので、文を引数にすると部品が薄くなる |
| CP-102-3 | 【規則】監査記録の書き手の ArchUnit の表 | 新しい部品を「書き手」の表に足し、3 つのサービスは書き手でなくなる（`auditRecords.append` を呼ぶのは部品とほかの既存の書き手だけ） | 表は変えない: 部品が表にないと規則が落ちる、または 3 つが書き手のまま残って寄せた意味が薄い |

画面、スキーマ、認可の変更はありません（確認必須の項目に当たらない）。業務の判断もありません。

## 設計

```plantuml
@startuml
title 範囲外の試行の記録（寄せた後）
class AdministrationScopeDenialService
class AssignedScopeDenialService
class UserRegistrationService
class "IndependentAuditAppender\n(新。名前は実装で決める)" as appender
interface AuditRecordRepository
AdministrationScopeDenialService --> appender : append(record)
AssignedScopeDenialService --> appender : append(record)
UserRegistrationService --> appender : append(record)
appender --> AuditRecordRepository
@enduml
```

状態、表と列、画面の遷移は変えないので、状態遷移図・ER 図・画面遷移図は省きます。組み立ては `IdentityConfiguration`（部品を `@Service` にするかは `LayerArchitectureTest` の規則に合わせて実装で決める）。

## 計画（承認の後に実行）

- [x] (1) 現状を固定する: 3 つのサービスの単体テストが、外側のトランザクションの中で呼ぶと例外になること、外では 1 件追記することを確かめている。足りない観点（`UserRegistrationService.denyOutOfScope` の同じ観点）があれば先に足し、成功を確かめる
- [x] (2) Red: 部品の単体テスト。外側のトランザクションがあれば例外、なければ追記が別のトランザクションで確定し、追記が失敗したら例外が呼び出し元に伝わること。部品がまだないので失敗する
- [x] (3) Green: 部品を作り、`IdentityConfiguration` で組み立てる
- [x] (4) リファクタリング: 3 つのサービスを部品の呼び出しに替える。1 つずつ置き換え、毎回 (1) のテストを流す。不要になった `TransactionTemplate`・`TransactionSynchronizationManager` の依存を外す
- [x] (5) 規則: `LayerArchitectureTest` の書き手の表を直し（CP-102-3）、ほかの `*ArchitectureTest` が通ることを確かめる
- [x] (6) 文書: W6 横断レビュー M-4 の状態、#54 の項目（コメントは承認を受けてから）、`architecture_backend` に「範囲外の試行の記録は部品を使う」1 行（書き場所は実装のときに決める）
- [x] (7) 品質ゲート（`spotlessApply check checkstyleTest`）、`AppendOnlyGrantIntegrationTest` と範囲外の試行の受入シナリオ（`@US-16` の該当）、`okf:check`、結果の記録と承認、コミット

画面と振る舞いが変わらないので、マニュアルは更新しません。

## 実行の記録（2026-12-15）

| 確認 | 結果 |
| :--- | :--- |
| 手順 (1) 固定 | `AssignedScopeDenialServiceTest` と `UserRegistrationServiceTest` は、書く・失敗が伝わる・外側のトランザクションで拒む、を固定していた。`AdministrationScopeDenialServiceTest` に「1 件書く」を足し、置き換える前に成功を確かめた |
| 手順 (2) Red | `IndependentAuditAppenderTest` 3 件（別のトランザクションで追記、失敗の伝播、外側では拒んで何も書かない）。部品がなくコンパイルで失敗することを確かめた |
| 手順 (3)・(4) | `IndependentAuditAppender` を作り、3 つのサービスが記録を作って渡す形に置き換えた。2 つの拒否のサービスは `TransactionTemplate` と `TransactionSynchronizationManager` の依存がなくなった。`UserRegistrationService` は登録の確定で使うので `TransactionTemplate` を残した |
| 手順 (5) 規則 | **規則は変えなかった。** `LayerArchitectureTest` の書き手の表は、範囲外の記録を作る呼び出し（`AuditRecord.adminScopeDenied` など）と記録のサービスの呼び出しを見ていて、`auditRecords.append` の呼び出し元は見ていない。作る側のクラスは同じなので、CP-102-3 の表の変更は要らなかった（アーキテクチャテストは全部成功） |
| 品質ゲート（`spotlessApply check checkstyleTest`） | 成功（12 分 56 秒）。部品の単体テスト 3 件、固定したテスト、アーキテクチャテスト、`AppendOnlyGrantIntegrationTest` を含む |
| 手順 (6) 文書 | `domain_model.md` に部品の行、W6 横断レビューの M-4 に対応済みの印 |

計画との違い:

- CP-102-3 は不要になった（上の「手順 (5)」）。承認した推奨の判断そのものは変わらず、実装で足す規則がなかった
- 調べたときに見落としていた 4 つ目がある。`AuditAccessDenialService`（Bolt 68。権限のない監査証跡の照会の記録）も、自分のトランザクションに追記する同じ形だが、**外側のトランザクションの確認がない**。部品に寄せると確認が足されて振る舞いが変わるので、この Bolt の範囲外にした。#54 に「部品に寄せるか」を残す（承認を受けてから書く）
## 見積り

| 作業 | 理想時間（仮定。実測の根拠はない） |
| :--- | ---: |
| (1)・(2)・(3) 固定と部品 | 50 分 |
| (4) 3 つの置き換え | 40 分 |
| (5)・(6) 規則と文書 | 30 分 |
| (7) 品質ゲートと記録 | 30 分 |
| 合計 | 150 分（半日以内） |

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | 置き換えで、追記のトランザクションの境界が変わり、拒否の記録が外側のロールバックと一緒に消える、または二重に書かれる | (1) で固定したテストと、範囲外の試行の統合テストで、置き換えの 1 件ごとに確かめる |
| R-2 | `ArchUnit` の「書き手」の規則が、部品の名前や置き場所で落ちる | (5) で先に規則を確かめる。ADR-019・028 の規則（書き手は 1 つ、共有カーネルのポートの実装は `interfaces.api.internal`）と食い違えば、規則を動かさず人に諮る |
| R-3 | 範囲を広げたくなる（M-5・M-6、パスワード再設定の守り） | この Bolt の範囲外。#54 に残す |

## 完了条件（DoD）

- [x] 3 つのサービスが、部品を呼ぶだけになっている（外側のトランザクションの確認と `TransactionTemplate` の写しが残っていない）
- [x] 外から見える振る舞い（記録の中身、記録が残る条件、画面）が変わっていない（既存の受入シナリオと統合テストが通る）
- [x] 品質ゲートが通った
- [x] 状態の行と索引を同じコミットで更新した
- [x] push と GitHub の操作は、指示・承認があったときだけ行った

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-15 | 初版（draft。CP-102-1〜3 は承認待ち） | anthropic/claude-sonnet-5-5 |
| 2026-12-15 | 人の承認（CP-102-1〜3 は推奨のまま）を記録した | anthropic/claude-sonnet-5-5 |
| 2026-12-15 | 実行の記録を足した（品質ゲートは成功。CP-102-3 は規則の変更が要らなかった） | anthropic/claude-sonnet-5-5 |
| 2026-12-15 | 人の承認（結果の確認、コミット、#54 へのコメント）を記録し、完了にした | anthropic/claude-sonnet-5-5 |
