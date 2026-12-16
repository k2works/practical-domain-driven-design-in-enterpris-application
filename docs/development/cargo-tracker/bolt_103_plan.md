---
type: Plan
title: "Bolt 103 計画 - 登録の範囲の判定の順を 1 か所にする（W6 レビュー M-5）"
description: "UserRegistrationService の judge と denyOutOfScope に写された「操作者 → 企業の有無 → 管理範囲」の判定を 1 か所にする内部の整理。画面・スキーマ・認可は変えない。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-16T00:43:41Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-16T00:29:17Z }
  - { by: human:kakimomokuri, at: 2026-12-16T00:43:41Z }
---

# Bolt 103 計画 - 登録の範囲の判定の順を 1 か所にする（W6 レビュー M-5）

#54（内部の返済）の W6 横断レビュー M-5「登録の範囲の判定の順の知識が 2 か所にある」を扱う Bolt（技術。内部の整理）。Bolt 102（M-4）で同じ `UserRegistrationService` の記録の手順を寄せた続き。

**状態**: **承認済み（2026-12-16、human:kakimomokuri。CP-103-1・2 は推奨のまま）。**完了（2026-12-16。結果の確認、コミット、#54 へのコメントを human:kakimomokuri が承認）。**

## ゴール

「システム管理者か → 企業はあるか → 管理範囲に入るか」の判定の順が `UserRegistrationService` の 1 か所にあり、登録の確定（`judge`）と範囲外の試行の記録（`denyOutOfScope`）の両方がそれを使う。外から見える振る舞い（拒否の種類、記録が残る条件、画面）は変わらない。

## 調べたこと（計画の根拠）

| 確認 | 結果 |
| :--- | :--- |
| 写しの場所 | `judge`（`UserRegistrationService.java:176-190`）の最初の 3 段と、`denyOutOfScope`（同 :140-148）の条件。どちらも「`SYSTEM_ADMIN` か、企業はあるか、`assignments.scopeOf(...).covers(...)` か」を別々に書いている |
| 食い違いの危険 | 判定の順や条件を片方だけ直すと、「範囲外なのに拒否の記録が残らない」または「範囲内なのに記録が残る」になる。IA-INV-14（範囲外の確定の試行は必ず記録）の守りが 2 か所に分かれている |
| 触らないもの | M-6（S-20 の再表示の型）、M-7〜M-10（テスト）、`AuditAccessDenialService`（#54 の決定待ち）。範囲を広げない |

## 確認ポイント（この Bolt の承認で決めること）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-103-1 | 【設計】共通にする形 | `UserRegistrationService` の private メソッドに、先頭 3 段（拒否、または通った企業）を返す形で取り出し、`judge` と `denyOutOfScope` が呼ぶ。新しいクラスは作らない | 別のクラスに分ける: 使うのはこのサービスだけで、部品が増えるだけ |
| CP-103-2 | 【規則】企業の読み込みの回数 | 1 回のまま（取り出した結果が企業を持ち、`judge` の後段がそれを使う） | 2 回読む: 簡単だが、同時の変更で判定が揺れる余地が増える |

画面、スキーマ、認可の変更はありません（確認必須の項目に当たらない）。業務の判断もありません。

## 設計

```plantuml
@startuml
title 登録の範囲の判定（寄せた後）
class UserRegistrationService {
  - scopeCheck(operator, companyId)
  - judge(...)
  + denyOutOfScope(...)
  + register(...)
}
UserRegistrationService ..> UserRegistrationService : judge / denyOutOfScope → scopeCheck
@enduml
```

状態、表と列、画面の遷移は変えないので、状態遷移図・ER 図・画面遷移図は省きます。

## 計画（承認の後に実行）

- [x] (1) 現状を固定する: `UserRegistrationServiceTest` が、操作者が管理者でない・企業がない・範囲外・範囲内の 4 つを、`check`・`register`・`denyOutOfScope` の 3 つの入口で確かめているかを調べ、足りない組み合わせを先に足して成功を確かめる
- [x] (2) Red: 判定の順を 1 か所にしたあとに壊れる観点（`denyOutOfScope` が、`judge` と同じ順で「管理者でない」「企業がない」を範囲外より先に拒むこと）を、足りなければ失敗するテストとして足す。すでに固定されていれば省き、その旨を記録する
- [x] (3) Green・リファクタリング: 先頭 3 段を private メソッドに取り出し、`judge` を置き換え、続けて `denyOutOfScope` を置き換える。1 つ置き換えるごとに (1) のテストを流す
- [x] (4) 文書: W6 横断レビュー M-5 に対応済みの印、`docs/log.md`（OKF）。#54 のコメントは承認を受けてから
- [x] (5) 品質ゲート（`spotlessApply check checkstyleTest`）、範囲外の試行の受入シナリオ（`@US-16` の該当）、`okf:check`、結果の記録と承認、コミット

画面と振る舞いが変わらないので、マニュアルは更新しません。

## 見積り

| 作業 | 理想時間（仮定。実測の根拠はない） |
| :--- | ---: |
| (1)・(2) 固定と足りない観点 | 40 分 |
| (3) 取り出しと 2 つの置き換え | 30 分 |
| (4) 文書 | 20 分 |
| (5) 品質ゲートと記録 | 30 分 |
| 合計 | 120 分（半日以内） |

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | 置き換えで判定の順が変わり、拒否の種類（`NotPermitted` / `CompanyNotFound` / `CompanyOutOfScope`）が入れ替わる | (1) の固定したテストを置き換えのたびに流す |
| R-2 | `denyOutOfScope` が「企業がない」を範囲外として記録してしまう（記録の対象が広がる） | (2) で、企業がないときは記録しないことを固定する |
| R-3 | 範囲を広げたくなる（M-6、`AuditAccessDenialService`） | この Bolt の範囲外。#54 に残す |

## 完了条件（DoD）

- [x] 判定の順（管理者 → 企業の有無 → 管理範囲）が 1 か所にあり、`judge` と `denyOutOfScope` が使っている
- [x] 外から見える振る舞いが変わっていない（既存のテストと受入シナリオが通る）
- [x] 品質ゲートが通った
- [x] 状態の行と索引を同じコミットで更新した
- [x] push と GitHub の操作は、指示・承認があったときだけ行った

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-16 | 初版（draft。CP-103-1・2 は承認待ち） | anthropic/claude-sonnet-5-5 |
| 2026-12-16 | 実行の記録を足した（品質ゲートは成功） | anthropic/claude-sonnet-5-5 |
| 2026-12-16 | 人の承認（結果の確認、コミット、#54 へのコメント）を記録し、完了にした | anthropic/claude-sonnet-5-5 |
