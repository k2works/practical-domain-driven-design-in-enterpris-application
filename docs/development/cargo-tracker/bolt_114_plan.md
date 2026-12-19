---
type: Plan
title: "Bolt 114 計画 - 監査記録の DB の権限（#53）と Host の扱い（#49）の確認"
description: "Release 1.2 の 4 番目の Bolt。監査記録の UPDATE・DELETE が DB の権限で止まることを固定し、偽の Host がアプリの応答に出るかを確かめて直す。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-19T10:49:33Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-19T08:56:14Z }
---

# Bolt 114 計画 - 監査記録の DB の権限（#53）と Host の扱い（#49）の確認

[リリース計画](release_plan.md)の Release 1.2 の 4 番目の Bolt。

**状態**: 確認ポイント CP-114-1〜3 は推奨のまま承認済み（2026-12-19、human:kakimomokuri の「ok」）。下の表は承認した内容。

## ゴール

1. 監査記録を、アプリケーション利用者が UPDATE・DELETE できないことを、表を名指ししたテストで固定する。
2. 偽の `Host` ヘッダーが、アプリの応答やリンクに出るかを確かめ、出る道は直す。

## 調べたこと（2026-12-19）

| 対象 | 事実 |
| :--- | :--- |
| 権限の付与 | Flyway の `afterMigrate` が、印 `[append-only]` の表の UPDATE・DELETE を剥奪する。`identity.audit_record` に印がある |
| 既存のテスト | `AppendOnlyGrantIntegrationTest` は、印の付いた表と更新できない表の一致を確かめる。**`audit_record` を名指ししていないので、印が外れても通る** |
| 運用タスク | `db:grants:verify` は同じ印で調べる。実環境では未実行 |
| メールのリンク | 設定の `cargotracker.public-base-url` から組み立てる。`Host` は使わない |
| 相対リダイレクト | Spring Boot 4.2 で Tomcat の相対リダイレクトが既定になった |
| 保存した要求 | ログインの成功の扱いと `TotpReEnrollmentController` は、`SavedRequest.getRedirectUrl()` を使う。これは**要求の `Host` から組み立てた絶対 URL**（コードと #49 のコメント。実行では未確認） |
| ALB | Terraform に `Host` の条件はない。任意の `Host` がアプリに届く構成 |

保存した要求は、その要求を送った本人の session に置かれます。攻撃者が、ほかの人のブラウザに偽の `Host` を送らせることは、通常はできません。危険は低いと見ていますが、間にキャッシュやプロキシが入ると変わります。

## 確認ポイント（この計画の承認で決めること）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-114-1 | 【テスト】監査記録の権限 | `audit_record` を名指ししたテストを足し、`db:grants:verify` の SQL を手元の PostgreSQL で 1 回実行して結果を残す | 既存の一致のテストで足りるとする |
| CP-114-2 | 【セキュリティ】保存した要求の移り先 | 偽の `Host` が移り先に出ることを確かめたら、移り先を**パスと問い合わせ文字列だけ**にする（認証の後の移動の扱いを変える） | 直さず、ALB の条件だけで防ぐ |
| CP-114-3 | 【構成】ALB の `Host` の制限 | この Bolt では Terraform を変えない。公開の URL が決まっていないので、「パイロット開始の条件」に残す | 変数で受ける条件を今足す（`apply` できないので確かめられない） |

## 計画（承認の後に実行）

- [x] (1) `audit_record` の UPDATE・DELETE が拒まれるテストを足す。印を外すと落ちることを一時的に確かめる
- [x] (2) 手元の PostgreSQL にマイグレーションを当て、`db:grants:verify` の SQL を実行して「違反なし」を記録する
- [x] (3) 偽の `Host` で、未認証の要求 → ログイン → TOTP と進み、移り先を確かめるテストを書く（先に失敗させる）。再登録の画面の「後で登録する」「続ける」も同じく確かめる
- [x] (4) 移り先をパスだけにする。元の画面に戻る既存のテストが緑のままであることを確かめる
- [x] (5) 品質ゲート、`okf:check`、#49・#53 へのコメント、計画の結果

(3) で `Host` が出ないと分かった場合は、(4) を行わず、テストだけを残します。

## 完了条件

- `audit_record` を名指しした権限のテストが通る。
- 偽の `Host` が、認証の後の移り先に出ないことがテストで固定されている。
- #49・#53 に、確かめた範囲と、実環境で未確認の範囲を書いている。
- 品質ゲートと `okf:check` が通る。

## リスク

| リスク | 対策 |
| :--- | :--- |
| 移り先の扱いを変えて、ログインの後に元の画面へ戻れなくなる | 既存の認証の統合テストと UI のシナリオで確かめる |
| テストの環境と、ALB の後ろの実環境で、`Host` の扱いが違う | 実環境で未確認と残す |

## 結果

- (1): `audit_record` を名指ししたテストを足した。印を外すと、このテストと集合の一致の 2 件が失敗し、戻すと通る。
- (2): `bootTestRun` の PostgreSQL 18.6 で `db:grants:verify` の SQL を実行し、違反なし。印の付いた表は 17、`audit_record` の権限は INSERT だけ。
- (3): 偽の `Host` は、認証の後の移り先にそのまま出た（`http://evil.example/…?continue`。失効の後、未認証で開いた画面、再登録の画面）。
- (4): 移り先をパスと問い合わせ文字列だけにした（`SavedRequestTarget`。先頭の連続するスラッシュは 1 つにする）。層の規則（ADR-012）が共有の関数への依存を拒否したので人に諮り、`application.internal.redirect` の例外を足した（2026-12-19、human:kakimomokuri の「ok」）。例外が広がらない規則「移り先の関数はJDKだけに依存する」も足した。
- (5) 品質ゲート: BUILD SUCCESSFUL（34 分 42 秒）。test 7,946 件（失敗 0、skip 1）、uiTest は実行 286 件（失敗 0。ほかの 286 件は組分けで対象外）。
- (5) 反映: `256ee5e1ce` を push し、cargo-tracker CI（check、ui 2 件、deploy-demo）と Deploy MkDocs が成功した。#53 と #49 にコメントした。実環境の確認が残るので、どちらも閉じていない。
