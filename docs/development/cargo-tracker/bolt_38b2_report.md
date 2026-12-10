---
type: Plan
title: "Bolt 38b2 終了報告 - 利用者の登録のサービスと監査（使えないハッシュ、範囲外の記録）"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-10T05:09:19Z }
verified:
  - { by: human:kakimomokuri, at: 2026-10-25T13:34:51Z }
---

# Bolt 38b2 終了報告 - 利用者の登録のサービスと監査（使えないハッシュ、範囲外の記録）

## 承認の議題（T-36。先に確かめてほしいこと）

システム管理者が管理範囲の企業に利用者を登録するサービスを作りました。画面がないので、普通の利用者から見える振る舞いは変わりません（画面は 38b3、招待のメールは 38b2b）。

| # | 確かめてほしいこと | 見る場所 |
| :--- | :--- | :--- |
| 1 | **判定の順と拒否**: 操作者 → 企業の有無 → 管理範囲 → 企業の有効性 → 表示名 → 登録の判定 → 重複のメールアドレス。「ない」と「範囲外」は別の値（38b3 の画面が同じ応答にする）、範囲外の無効な企業は範囲外として扱う、重複は値で返す（同時の登録は一意制約の例外をトランザクションの外で値にする） | `UserRegistrationService`、`UserRegistrationRefusal` |
| 2 | **範囲外の記録（構造）**: 確定（`register`）で範囲外の企業へ登録しようとしたときだけ、その試行（`ADMIN_SCOPE_DENIED`、対象は企業）を別のトランザクションで書く。`check` は書かない。外側のトランザクションの中では例外にする（合流すると記録が消えるため）。ArchUnit の規則は変えていない。**「書き手は 1 か所」を守る規則はない**（規則が守るのは記録のサービスへの依存だけ）。`AuditRecord.adminScopeDeniedCompany` を呼ぶ部品を登録のサービスに限る規則を足すか、決めてほしい（開発レビューの指摘。規則の追加は人に諮る） | architecture_backend の S-20 の画面の構造の段落 |
| 3 | **セキュリティ**: 使えないハッシュ（乱数の平文を bcrypt にして捨てる。照合は常に一致せず時間も同じ）。ログインの道の try を `EmailAddress.of` だけに狭め、読めない利用者の行のときだけ監査の理由が `SERVICE_ERROR` になる（開始準備で受け入れた差） | `BcryptUnusablePasswordHashIssuer`、`CargoUserDetailsService` |
| 4 | **監査**: `USER_REGISTERED`（対象は新しい利用者・版 0・変更後は役割の名前。メールアドレスと表示名は書かない） | `AuditRecord.userRegistered` |

計画は 2026-10-25 に承認を受けた（`0e86e0287`）。計画から変えたのは、開発レビューの指摘で、範囲外の記録のガードのテスト（変異 V10）、`register` の Javadoc（外側のトランザクションの外で呼ぶ）、監査に個人情報が残らないことの確かめを行のすべての列に広げたこと、拒否で監査が増えないことの確かめ、行 2 の対照、ロールバックの原因の確かめを足したこと。行 12b の確かめは計画の `AuthenticationSecurityIntegrationTest` でなく `AuthenticationErrorHandlingIntegrationTest` に置いた（ログインの失敗の監査の確かめと同じクラス）。

### Red の確かめ

| テスト | 落ちた理由（中身を作る前） |
| :--- | :--- |
| 監査の形（`AuditRecordTest`） | 空の工場が null を返した |
| 使えないハッシュ（行 12） | 平文がいつも同じ（乱数を入れていない） |
| 保存の口（行 1 の `granted_by`） | 空の口が `add` に任せ、`granted_by` が null |
| 登録のサービス（行 1〜11 の 18 件） | 空のサービスがどの登録も受け付けて何も書かなかった |
| ログインの道（行 13b） | 役割 0 件の利用者が「見つからない」に吸い込まれ、`SERVICE_ERROR` を書かなかった |
| 行 12b・13 | 今の実装で緑（守りの行） |

## 基本情報

| 項目 | 内容 |
| :--- | :--- |
| Bolt | 第 38b2 回（W6 の 20 本目。38b2・38b2b の 1 つ目） |
| 期間 | 2026-10-25（計画の承認の記録 `0e86e0287` から、終了報告の承認の依頼まで） |
| 対象 | `UserRegistrationService`・`UserRegistrationCheck`・`UserRegistrationOutcome`・`UserRegistrationRefusal`、`UnusablePasswordHashIssuer`・`BcryptUnusablePasswordHashIssuer`、`UserRepository.addRegistered`、`AuditRecord`・`AuditAction`、`CargoUserDetailsService`、`IdentityConfiguration`、テスト、設計の文書、release_plan |
| GitHub | [#14](https://github.com/k2works/practical-domain-driven-design-in-enterpris-application/issues/14) |
| SP | 0 |
| 計画 | [Bolt 38b2 計画](bolt_38b2_plan.md) |

## 成果

| ステップ | 結果 | コミット |
| :--- | :--- | :--- |
| 1〜4. 設計の文書、監査と使えないハッシュと保存の口、登録のサービス、ログインの道 | 上の議題 1〜4。T-197 の突き合わせをしてからコミットした | `5b9c9f1f1` |
| 5. 品質ゲートと開発レビュー | 変異 10 個、レビューの指摘の反映 | `5b9c9f1f1` |
| 6. 終了報告 | release_plan（更新履歴） | この報告のコミット |

## 品質ゲート

| ゲート | 結果 |
| :--- | :--- |
| テスト | `check` 3033 件、失敗 0（前の 3002 件から 31 件増えた。`test` の XML で数えた）。`uiTest` 294 件、失敗 0（件数は前と同じ） |
| 変異 | V1 管理範囲を見ない（行 3b）、V2 企業の有効性を見ない（行 5）、V3 重複を先に確かめない（行 8）、V4 監査を書かない（行 1・9・10）、V5 `granted_by` を入れない（行 1）、V6 平文を固定にする（行 12）、V7 `findUser` の try を戻す（行 13b）、V8 範囲と有効性の順を入れ替える（行 3b）、V9 表示名の長さを見ない（行 6）、V10 範囲外の記録のガードを消す（レビューで足したテスト）: すべて落ちた（バイトのまま読み書きした。T-200） |
| SonarQube | PASS（新しいコードの網羅率 95.9%、重複 0.04%、違反 0）。1 回目は名前のないパターンの使わない型（INFO 1 件）で落ち、`instanceof` の 2 段に直した |
| `okf:check` | ERROR 0 |
| CI | `5b9c9f1f1` で `check`・`ui`・`deploy-demo` が 1 回で成功した。デモ環境は v422 で動いている |

### 開発レビューの指摘と扱い（主なもの）

| 重大度 | 指摘 | 扱い |
| :--- | :--- | :--- |
| 中 | 範囲外の記録のガード（外側のトランザクションの中では例外）にテストがない | 足し、V10 で落ちることを確かめた |
| 中 | 外側のトランザクションに合流すると、拒否と重複で外側を rollback-only にする | `register` の Javadoc に書き、行 9 のテストに注を足した。38b3 の計画の確認ポイントに送る |
| 中 | 「書き手は 1 か所」を守る規則がない | architecture_backend に規則の範囲を書いた。規則を足すかは議題 2 で諮る |
| 低〜中 | domain_model の `AuditAction` と data_model の `action` の一覧に `USER_REGISTERED` がない | 足した |
| 低 | 監査に個人情報が残らない確かめが弱い、拒否で監査が増えないことを数えていない、行 2 の対照、ロールバックの原因、release_plan の 38b3 の行の順 | 直した |
| 低 | 書式文字（U+202E など）や NBSP だけの表示名が通る | 38b3 の開始準備で諮る（既知の課題） |
| 低 | 使えないハッシュの実装が `PasswordEncoder` を直接受ける（`PasswordHasher` と重なる） | 残した（任意。実装の形は前例と同じく PasswordEncoder を受ける） |
| 低 | 既にいる利用者の行が読めないと登録の判定が 500 になる | 残した（データの不整合を外へ出す方針。既知の課題）。#53 で直した（使用済みのメールアドレスとして断り、ERROR を残す） |
| 低 | テストの完全修飾名 | 残した（書き方だけ） |

## デモ項目

画面がないので、動画・キャプチャ・マニュアルは変えていない（動画は 38b4）。

## 判断と学び

- 「存在を示さない」は、前例どおり値を分けたまま応答で守ると、記録の取り違えがない（同じ値にして印を持たせる案は、名前と意味が食い違う）
- 一意制約の例外を値にするときは、トランザクションの外で捕まえる。中で捕まえると、続けて書く道で中断したトランザクションを踏む
- 「書き手は 1 か所」と書くときは、規則が何を守っているか（依存か、呼び出しか）を文書に書く（T-153 の再確認）

### ふりかえり（KPT）

- Keep: 2 つの整合性検証で、ArchUnit の規則に当たる設計（範囲外の記録の書き手）を計画の段階で見つけ、人に諮れた。変異 10 個がすべて落ちた
- Problem: 計画で「書き手は 1 か所」と書いたが、規則がそれを守っているかを確かめなかった（開発レビューで分かった）
- Try:
  - T-205: 「書き手は 1 か所」「呼び手は 1 か所」と書くときは、それを守る ArchUnit の規則（依存か呼び出しか）を計画の確認ポイントに挙げ、ないなら足すかを諮る

### 既知の課題（後に持ち込む）

- 「書き手は 1 か所」を守る規則がない（議題 2 の決定で、Bolt 38b2b で規則を足す）
- 書式文字や NBSP だけの表示名（38b3 の開始準備で諮る）
- 外側のトランザクションに合流したときの rollback-only（38b3 の画面は `@Transactional` の外で呼ぶ）
- 既にいる利用者の行が読めないと登録の判定が 500 になる（データの不整合を外へ出す方針。#53 で直した）
- 範囲外のときだけ記録で応答時間が違う（Bolt 34b の既知の課題。#50、38e）

## 次の Bolt

Bolt 38b2b（招待の発行とメール。開始準備は `opening-iteration` で）。

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-10-25 | 終了報告を承認した（議題 1〜4）。議題 2 は、範囲外の企業の記録を作る部品を登録のサービスに限る ArchUnit の規則を Bolt 38b2b で足すと決めた（human:kakimomokuri） | anthropic/claude-opus-5-5、承認 human:kakimomokuri |
| 2026-10-25 | 初版作成（承認待ち） | anthropic/claude-opus-5-5 |

## 関連ドキュメント

- [Bolt 38b2 計画](bolt_38b2_plan.md)、[リリース計画](release_plan.md)（W6 節の 38b2・38b2b の行）
- [Bolt 38b 終了報告](bolt_38b_report.md)、[Bolt 34b 終了報告](bolt_34b_report.md)、[Bolt 34f 終了報告](bolt_34f_report.md)（範囲外の記録の規則）
- [ドメインモデル](../../design/cargo-tracker/domain_model.md)、[データモデル](../../design/cargo-tracker/data_model.md)、[バックエンドのアーキテクチャ](../../design/cargo-tracker/architecture_backend.md)、[非機能要件](../../design/cargo-tracker/non_functional.md)
