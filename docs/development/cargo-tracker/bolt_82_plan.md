---
type: Plan
title: "Bolt 82 計画 - 起動時の守りの環境判定と、新しい表の削除禁止、検査ロールの権限"
description: "W12 の Bolt 82（技術、SP 0）の計画。W12 週全体レビューの H-1（本番の既定のプロファイルで起動時の守りが効かない）、H-2（新しい表の削除禁止の印がない）、H-8（検査ロールの KMS 権限と GetObjectTagging の範囲）を直す。判定の方式、スキーマ、Terraform の、承認が要る判断を含む。"
tags: [plan]
status: draft
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-03T02:18:07Z }
---

# Bolt 82 計画 - 起動時の守りの環境判定と、新しい表の削除禁止、検査ロールの権限

[W12 計画](iteration_plan-W12.md)に、週全体レビュー（[w12_review_20261202](../../review/cargo-tracker/w12_review_20261202.md)）の結果として足す技術 Bolt（SP 0）。Bolt 80 の週全体レビューで見つかった、安全とスキーマと権限の 3 件（H-1・H-2・H-8）を W12 の中で直す。2026-12-02 に、人が「Bolt 82 を立てる」を選んだ（AskUserQuestion）。ほかの指摘（H-3〜H-7、H-9〜H-11）は W13 の計画の入力として完了報告書に持ち越す。

**状態**: **W12 では実施しません（2026-12-03）。** 人が「Bolt 82 を除いて W12 を締め、H-1・H-2・H-8 は W13 の最初の Bolt に持ち越す」を選びました。この計画は draft のまま、W13 の最初の Bolt の下書きとして残します。[W13 計画](iteration_plan-W13.md)の CP-6 で、CP-82-1（共通の判定）・CP-82-2（3 表の印）・CP-82-3（鍵と範囲を絞る）は、推奨のとおり決まりました（2026-12-03、human:kakimomokuri）。CP-82-4・CP-82-5 は、この Bolt の計画の承認で取ります。W13 の開始準備で、番号・見積り（W13 計画では 180 分）を引き直します（人は 2026-12-02 の承認の質問に「修正が必要」と答えましたが、直す点は示されていません。W13 の計画で聞きます）。

## 調べて分かったこと（2026-12-02。ファイルを読んで確かめた）

| # | 事実 | 影響 |
| :--- | :--- | :--- |
| F-1 | `ops/terraform/environments/production/variables.tf` の `spring_profile` の既定は `"production"`、ステージングは `"staging"`。同じ環境の `deployment_environment` は `"production"`・`"staging"`（モジュールの検証は `staging`・`production` だけを許す）。`modules/application/variables.tf` の `spring_profile` の検証は `dev`・`demo`・`test` を拒むだけで、`prod` を求めない | 本番のタスクには `SPRING_PROFILES_ACTIVE=production` と `CARGOTRACKER_DEPLOYMENT_ENVIRONMENT=production` が渡る |
| F-2 | アプリの 4 つの守りは `Profiles.of("staging \| prod")` だけを見る: `RequiredDocumentStorageGuard`（Bolt 60）、`NotificationMailGuard`、`DevLoginGuard`、`IdentityConfiguration.publicBaseUrl`。`production` は含まれない | 本番の既定では、(a) 書類の保存が S3 でなくローカル（検査の状態は既定で検査済み）になり、検査を素通りする、(b) 通知の SMTP の確認が効かない、(c) 公開の URL の https と localhost の確認が効かない、(d) dev の設定の混入を止めない |
| F-3 | `DevProfileGuard` は `cargotracker.deployment.environment` を読み、`local`・`demo` 以外で dev を拒む（#48 K-03）。環境の名前のない `bootRun`・テスト・Heroku のデモは通す | 環境の名前は、すでにある信頼できる入力。ただし名前がないときは通す設計 |
| F-4 | デモ（Heroku）は `SPRING_PROFILES_ACTIVE=dev`（`ops/scripts/deploy_demo.js`）で、環境の名前は設定しない | デモと開発とテストはローカルを使う（今までどおり） |
| F-5 | 追記専用・削除禁止の印は、表の `COMMENT ON TABLE` の末尾の `[append-only]`・`[no-delete]` で、`afterMigrate__grant_app_user.sql` が印のある表の DELETE（追記専用は UPDATE も）の権限を外す。W12 の表のうち印があるのは `external_data.manual_entry`（`[append-only]`）だけ | `tracking.correction`・`tracking.draft_revision`・`external_data.outage` に印がなく、アプリの利用者が行を DELETE できる。`recovery_reconciliation`・`reconciliation_discrepancy` は、復旧照合の作り直しで行を消すので印を付けない |
| F-6 | `AppendOnlyGrantIntegrationTest`（`integration/`）が、印のある表の権限を PostgreSQL で確かめる。一覧に W12 の表がない | 一覧に足す |
| F-7 | `modules/malware_protection_role/main.tf` の `DecryptViaS3` は `resources = ["*"]`（条件は `kms:ViaService` だけ）。`modules/storage` のバケットの暗号化は `sse_algorithm = "aws:kms"` で鍵を指定していない（AWS 管理の鍵 `aws/s3`）。`modules/application/main.tf` の `task_storage` は `s3:GetObjectTagging` を、外部原本と必要書類の両方のバケットに付けている | KMS は AWS 管理の鍵（別名 `alias/aws/s3`）の ARN に絞れる。アプリの `GetObjectTagging` は必要書類のバケットだけにできる |
| F-8 | 既存の移行は版番号が `V20261202120000` まで使われている。同じ日の版が `common` と `postgresql` で重なると Flyway の検証が全部を落とす（Bolt 81 で起きた） | 新しい移行は `V20261202130000` を使い、足す前に `ls` で重なりを確かめる |

## 確認ポイント（承認が要る判断）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-82-1 | 【認可・外部連携】ステージング・本番かどうかの判定 | **共通の判定を 1 か所に作り、4 つの守りがそれを使う。** ステージング・本番とみなす条件は、プロファイルが `staging`・`prod`・`production` のいずれか、**または** `cargotracker.deployment.environment` が `staging`・`production`（どちらかが当たれば S3 を求める。安全側に倒す）。置き場所は `platform`（アーキテクチャの規則を確かめる）。Terraform の既定値は変えない。判断は ADR-027 に残す | (b) 判定を環境の名前だけにする: プロファイル名だけで起動した場合に守りが外れる。(c) ローカルを許す側を `dev`・`test` に名指しし、それ以外は S3 を求める: Heroku のデモ（`dev`）は通るが、プロファイルなしの起動（テスト、一部の `bootRun`）で S3 を求めて起動が止まる。(d) Terraform の既定を `prod` に変える: アプリ側の判定が弱いまま残る |
| CP-82-2 | 【スキーマ】削除禁止の印 | 新しい移行 `V20261202130000__mark_w12_tables_no_delete.sql`（共通）で `COMMENT ON TABLE` を足す: `tracking.draft_revision` は `[append-only]`、`tracking.correction` と `external_data.outage` は `[no-delete]`。既存の移行は変えない。`AppendOnlyGrantIntegrationTest` の一覧に足し、`SchemaCommentIntegrationTest` の書式（日本語名 + 印）に合わせる。本番・ステージングにはまだ適用していない（`afterMigrate` が次の配備で権限を外す） | 訂正も `[append-only]`: 訂正は状態を UPDATE する（承認・却下）ので不可。印を付けない: T-INV-01 が DB の権限で守られない |
| CP-82-3 | 【外部連携】Terraform の権限 | `malware_protection_role` の KMS を `data.aws_kms_alias`（`alias/aws/s3`）の鍵の ARN に絞る。`application` の `s3:GetObjectTagging` は、必要書類のバケットだけに付ける（別の文に分ける）。`fmt`・`validate` だけ。`apply` はしない。鍵のポリシーが検査のロールを許すかは、実環境で人が確かめる項目に足す（AWS 管理の鍵の既定のポリシーは同じアカウントの IAM の許可で足りる、と公式の資料で確かめてから書く） | 鍵をカスタマー管理にする: 鍵の管理が増え、Bolt の範囲を超える |
| CP-82-4 | 【進め方】ADR | **ADR-027（環境の判定を 1 か所にまとめる）を足す。** 短く、CP-82-1 の決定と、ほかの案を退けた理由を書く。`creating-adr` に従う | ADR を足さず計画の結果だけに書く: 認可と外部連携の判断が残らない |
| CP-82-5 | 【外部の操作】push | この承認に push と GitHub への書き込みを含めない。push は、人が明示的に指示したときだけ。`apps/cargo-tracker/**` を含むので、push するとデモ環境に配備される（`deploy-demo`） | — |

## 計画（承認の後に実行）

- [ ] (1) 判定の単体テストを先に書いて失敗を確かめる。プロファイル `staging`・`prod`・`production`、環境の名前 `staging`・`production` のどちらかでステージング・本番とみなし、`dev`・`test`・`demo`・プロファイルなし・環境の名前なしはみなさない。`dev` と `production` を併用したときはステージング・本番とみなす（安全側）
- [ ] (2) 4 つの守りのテストを先に書いて失敗を確かめる: `production` のプロファイルと、環境の名前だけが `production` の場合に、書類の保存は S3 を求める・メールは SMTP を求める・公開の URL は https を求める・dev の設定の混入は起動を止める
- [ ] (3) 共通の判定（`platform`）を作り、4 つの守りがそれを使うようにして、(1)(2) を通す。`ArchitectureTest` と `LivingGlossaryConsistencyTest` を確かめる
- [ ] (4) `AppendOnlyGrantIntegrationTest` の一覧に W12 の表を足して失敗を確かめ、移行 `V20261202130000`（印）を足して通す。足す前に版の重なりを `ls` で確かめる
- [ ] (5) Terraform（KMS の範囲、`GetObjectTagging` の範囲）。`terraform fmt`・`validate`（ステージング・本番）。`apply` はしない
- [ ] (6) ADR-027、`data_model.md`（印）、`test_strategy.md`、運用要件に環境の判定の注意（あれば）。Bolt 80 の週全体レビューの記録に「Bolt 82 で直した」を足す。全部の品質ゲートを流して、この計画に結果を書く

見積りは 150 分です。マニュアルは直さない（画面と操作が変わらないため）。

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | 判定を厳しくすると、プロファイルが `production` のままローカル向けの設定で起動していた経路が止まる | ステージング・本番のタスク定義は、すでにバケット・SMTP・https の URL を渡す前提（Bolt 33・60）。(2) のテストで、足りない設定が起動を止めることを確かめる。デモ（`dev`）とテストは判定に当たらない |
| R-2 | 印を付けた表に、アプリがすでに DELETE を使っている | 訂正・停止・下書きの修正の永続化は DELETE を使わない（`grep` で確かめる）。使っていれば止まって諮る |
| R-3 | 移行の版が重なる | F-8 のとおり、足す前に確かめる |

## 完了条件（DoD）

- [ ] `production` のプロファイルでも、環境の名前だけが `production` でも、書類の保存は S3 を求める（テストで確かめた）。メール・公開の URL・dev の設定の混入の守りも同じ
- [ ] `tracking.correction`・`tracking.draft_revision`・`external_data.outage` の印が付き、アプリの利用者が DELETE できないことを PostgreSQL のテストで確かめた
- [ ] Terraform が `validate` を通る。`apply` はしていない
- [ ] ADR-027 がある
- [ ] `check`・`documentationTest`・`uiTest` が成功する

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-02 | 初版（draft） | anthropic/claude-sonnet-5-5 |
| 2026-12-03 | W12 では実施せず、W13 の最初の Bolt の下書きとして残すと記録した | anthropic/claude-sonnet-5-5 |
