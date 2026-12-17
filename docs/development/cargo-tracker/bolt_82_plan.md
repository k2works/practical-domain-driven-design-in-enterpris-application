---
type: Plan
title: "Bolt 82 計画 - 起動時の守りの環境判定と、新しい表の削除禁止、検査ロールの権限"
description: "W13 の最初の Bolt 82（技術、SP 0、180 分）の計画。W12 週全体レビューの H-1（本番の既定のプロファイルで起動時の守りが効かない）、H-2（新しい表の削除禁止の印がない）、H-8（検査ロールの KMS 権限と GetObjectTagging の範囲）を直す。判定の方式、スキーマ、Terraform の、承認が要る判断を含む。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-03T09:30:12Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-03T05:12:48Z }
---

# Bolt 82 計画 - 起動時の守りの環境判定と、新しい表の削除禁止、検査ロールの権限

[W12 計画](iteration_plan-W12.md)に、週全体レビュー（[w12_review_20261202](../../review/cargo-tracker/w12_review_20261202.md)）の結果として足す技術 Bolt（SP 0）。Bolt 80 の週全体レビューで見つかった、安全とスキーマと権限の 3 件（H-1・H-2・H-8）を W12 の中で直す。2026-12-02 に、人が「Bolt 82 を立てる」を選んだ（AskUserQuestion）。ほかの指摘（H-3〜H-7、H-9〜H-11）は W13 の計画の入力として完了報告書に持ち越す。

**状態**: **承認済み（2026-12-03、human:kakimomokuri。CP-82-4・CP-82-5 は推奨のまま）。実装は終わり、報告は承認済みです（2026-12-03、human:kakimomokuri。推奨のまま）。push と GitHub への書き込みは含みません。** W13 の最初の Bolt です（W12 では実施せず、2026-12-03 に人が持ち越しを選びました）。CP-82-1（共通の判定）・CP-82-2（3 表の印）・CP-82-3（鍵と範囲を絞る）は、[W13 計画](iteration_plan-W13.md)の CP-6 で推奨のとおり決まりました（2026-12-03、human:kakimomokuri）。この計画の承認で、CP-82-4（ADR-027 を足す）と CP-82-5（push なし）も推奨のとおり決まりました。 検証は、`validating-iteration-plan` は事実の確認で代え（技術 Bolt のため）、`validating-design` は実施しました（下の「検証の結果」）。実装は 2026-12-03 に、/goal の W13 の指示で始めました。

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

## 検証の結果（2026-12-03）

| 検証 | 結果 |
| :--- | :--- |
| 事実の再確認（`validating-iteration-plan` の代わり） | F-2 は、コードで 4 か所（`RequiredDocumentStorageGuard`・`NotificationMailGuard`・`DevLoginGuard`・`IdentityConfiguration.publicBaseUrl`）が `staging \| prod` だけを見ていることを再確認した。F-7 は、`modules/application/main.tf` の `s3:GetObjectTagging`（243 行）と `modules/malware_protection_role/main.tf` の `kms:`（88 行）を再確認した。R-2 は、W12 の表に DELETE を使うのは `recovery_reconciliation`（印を付けない表）だけであることを確かめた。F-8 は、版は `V20261202120000` が最後で、新しい版（`V20261202130000`）は空いていることを確かめた |
| 軸 A（開発戦略） | W13 は終盤・アウトサイドイン。技術 Bolt は局面を変えない。ただし判定の部品は小さな単体のテストから始めるので、アウトサイドインの例外になる。理由は、画面の入口がなく、起動時の検査が入口のため（起動の統合テストを (2) に置いて外側から確かめる） |
| 軸 B（設計トピック） | ADR は `docs/adr/cargo-tracker/`（最後は 026）。ADR-027 は空いている。`data_model.md` に印を足す。`test_strategy.md` に環境の判定の行を足す |
| 軸 C（過去計画の連続性） | 印の書式は Bolt 77〜79 の移行と `SchemaCommentIntegrationTest`（日本語名 + 印）に合わせる。層の規則は ADR-017（外部の技術のポートは `domain.model.aggregates`）。判定は技術の関心事で `platform` に置く。`platform` には今 `mybatis` と `web` だけがあり、新しい下位パッケージ（`environment`）を足すので、`ArchitectureTest` の規則（他のコンテキストへの依存の禁止）を (3) で確かめる |
| W12 の決まり 4〜6 | 決まり 4（守りが見る環境の名前を、Terraform の既定値とテストで突き合わせる）は、完了条件に入れた。決まり 5（Sonar は 3 本ごと）は、W13 の最初の Bolt なので対象外（Bolt 84 の後）。決まり 6（状態の行と索引を同じコミットで更新）は、完了条件に入れた |

## 確認ポイント（承認が要る判断）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-82-1（決定済み） | 【認可・外部連携】ステージング・本番かどうかの判定 | **共通の判定を 1 か所に作り、4 つの守りがそれを使う。** ステージング・本番とみなす条件は、プロファイルが `staging`・`prod`・`production` のいずれか、**または** `cargotracker.deployment.environment` が `staging`・`production`（どちらかが当たれば S3 を求める。安全側に倒す）。置き場所は `platform`（アーキテクチャの規則を確かめる）。Terraform の既定値は変えない。判断は ADR-027 に残す | (b) 判定を環境の名前だけにする: プロファイル名だけで起動した場合に守りが外れる。(c) ローカルを許す側を `dev`・`test` に名指しし、それ以外は S3 を求める: Heroku のデモ（`dev`）は通るが、プロファイルなしの起動（テスト、一部の `bootRun`）で S3 を求めて起動が止まる。(d) Terraform の既定を `prod` に変える: アプリ側の判定が弱いまま残る |
| CP-82-2（決定済み） | 【スキーマ】削除禁止の印 | 新しい移行 `mark_w12_tables_no_delete`（共通。版は、実装の日に最後の版より大きく、`common`・`postgresql`・`h2` で重ならない番号にする。今は `V20261202130000` が空いている）で `COMMENT ON TABLE` を足す: `tracking.draft_revision` は `[append-only]`、`tracking.correction` と `external_data.outage` は `[no-delete]`。既存の移行は変えない。`AppendOnlyGrantIntegrationTest` の一覧に足し、`SchemaCommentIntegrationTest` の書式（日本語名 + 印）に合わせる。本番・ステージングにはまだ適用していない（`afterMigrate` が次の配備で権限を外す） | 訂正も `[append-only]`: 訂正は状態を UPDATE する（承認・却下）ので不可。印を付けない: T-INV-01 が DB の権限で守られない |
| CP-82-3（決定済み） | 【外部連携】Terraform の権限 | `malware_protection_role` の KMS を `data.aws_kms_alias`（`alias/aws/s3`）の鍵の ARN に絞る。`application` の `s3:GetObjectTagging` は、必要書類のバケットだけに付ける（別の文に分ける）。`fmt`・`validate` だけ。`apply` はしない。鍵のポリシーが検査のロールを許すかは、実環境で人が確かめる項目に足す（AWS 管理の鍵の既定のポリシーは同じアカウントの IAM の許可で足りる、と公式の資料で確かめてから書く） | 鍵をカスタマー管理にする: 鍵の管理が増え、Bolt の範囲を超える |
| CP-82-4（決定済み） | 【進め方】ADR | **ADR-027（環境の判定を 1 か所にまとめる）を足す。** 短く、CP-82-1 の決定と、ほかの案を退けた理由を書く。`creating-adr` に従う | ADR を足さず計画の結果だけに書く: 認可と外部連携の判断が残らない |
| CP-82-5（決定済み） | 【外部の操作】push | この承認に push と GitHub への書き込みを含めない。push は、人が明示的に指示したときだけ。`apps/cargo-tracker/**` を含むので、push するとデモ環境に配備される（`deploy-demo`） | — |

## 計画（承認の後に実行）

- [x] (1) 判定の単体テストを先に書いて失敗を確かめる。プロファイル `staging`・`prod`・`production`、環境の名前 `staging`・`production` のどちらかでステージング・本番とみなし、`dev`・`test`・`demo`・プロファイルなし・環境の名前なしはみなさない。`dev` と `production` を併用したときはステージング・本番とみなす（安全側）
- [x] (2) 4 つの守りのテストを先に書いて失敗を確かめる: `production` のプロファイルと、環境の名前だけが `production` の場合に、書類の保存は S3 を求める・メールは SMTP を求める・公開の URL は https を求める・dev の設定の混入は起動を止める
- [x] (3) 共通の判定（`platform`）を作り、4 つの守りがそれを使うようにして、(1)(2) を通す。`ArchitectureTest` と `LivingGlossaryConsistencyTest` を確かめる
- [x] (4) `AppendOnlyGrantIntegrationTest` の一覧に W12 の表を足して失敗を確かめ、移行（印）を足して通す。足す前に版の重なりを `ls` で確かめる。`SchemaCommentIntegrationTest` も通す
- [x] (5) Terraform（KMS の範囲、`GetObjectTagging` の範囲）。`terraform fmt`・`validate`（ステージング・本番）。`apply` はしない
- [x] (6) ADR-027、`data_model.md`（印）、`test_strategy.md`、運用要件に環境の判定の注意（あれば）。Bolt 80 の週全体レビューの記録に「Bolt 82 で直した」を足す。この計画の「状態」の行と索引を同じコミットで更新する（決まり 6）。全部の品質ゲートを流して、この計画に結果を書く

見積りは **180 分**（[W13 計画](iteration_plan-W13.md)に合わせた。内訳: (1)(2) 40、(3) 40、(4) 30、(5) 25、(6) 25、全部の品質ゲートの待ちと見直し 20。実測がなく仮定）。マニュアルは直さない（画面と操作が変わらないため）。

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | 判定を厳しくすると、プロファイルが `production` のままローカル向けの設定で起動していた経路が止まる | ステージング・本番のタスク定義は、すでにバケット・SMTP・https の URL を渡す前提（Bolt 33・60）。(2) のテストで、足りない設定が起動を止めることを確かめる。デモ（`dev`）とテストは判定に当たらない |
| R-2 | 印を付けた表に、アプリがすでに DELETE を使っている | 訂正・停止・下書きの修正の永続化は DELETE を使わない（`grep` で確かめる）。使っていれば止まって諮る |
| R-3 | 移行の版が重なる | F-8 のとおり、足す前に確かめる |

## 完了条件（DoD）

- [x] `production` のプロファイルでも、環境の名前だけが `production` でも、書類の保存は S3 を求める（テストで確かめた）。メール・公開の URL・dev の設定の混入の守りも同じ
- [x] `tracking.correction`・`tracking.draft_revision`・`external_data.outage` の印が付き、アプリの利用者が DELETE できないことを PostgreSQL のテストで確かめた
- [x] Terraform が `validate` を通る。`apply` はしていない
- [x] ADR-027 がある
- [x] 守りが見る環境の名前（`staging`・`prod`・`production`・`production` の環境の名前）を、Terraform の既定値（`spring_profile`・`deployment_environment`）とテストで突き合わせた（決まり 4）
- [x] 計画の「状態」の行と索引を、同じコミットで更新した（決まり 6）
- [x] `check`・`documentationTest`・`uiTest` が成功する（`./gradlew spotlessApply check documentationTest uiTest --continue --offline`、`npx gulp manual:build`）

## 結果（2026-12-03）

| 項目 | 結果 |
| :--- | :--- |
| H-1 | `platform.environment.DeploymentEnvironment` に判定を 1 か所にまとめた。プロファイル `staging`・`prod`・`production`、または環境の名前 `staging`・`production` で、ステージング・本番とみなす。4 つの守り（書類の保存・メール・dev だけの設定・公開の URL）が使う。それぞれのテストで、`production` のプロファイルと、環境の名前だけが `production` の場合を確かめた。赤を先に確かめた（判定 3 件、守り 5 件の失敗） |
| 層の規則 | 判定を `infrastructure` から使うと「platform は参照されない」に反した。人に諮り（2026-12-03）、`platform.environment` を `infrastructure` の層からだけ参照できる例外を足した（`LayerArchitectureTest`）。判定は Spring の型に依存させず、素の値を受ける形にして、`platform` の規則は変えなかった |
| H-2 | 移行 `V20261203100000__mark_w12_tables_protected.sql`。`draft_revision` は `[append-only]`、`correction` と `outage` は `[no-delete]`。移行を外して `AppendOnlyGrantIntegrationTest` の失敗を確かめ、戻して通した。W12 の表で DELETE を使うのは `recovery_reconciliation` だけで、印は付けていない |
| H-8 | `malware_protection_role` の KMS を `alias/aws/s3` の鍵の ARN に絞った。アプリの `GetObjectTagging` は必要書類のバケットだけにした。`terraform fmt`・`validate`（ステージング・本番）は通り、`apply` はしていない |
| ADR | ADR-027（status draft。承認は報告で取る）。`data_model.md`・`test_strategy.md`・W12 のレビュー記録を更新した |
| 品質ゲート | `./gradlew spotlessApply check documentationTest uiTest --continue --offline` が成功（41 分 38 秒）。`npx gulp manual:build` も成功。`okf_check` は ERROR 0 / WARN 11 |
| 決まり 4・6 | 決まり 4: 守りが見る名前を、Terraform の既定値（`production`・`staging`）と `DeploymentEnvironmentTest` の一覧で突き合わせた。決まり 6: この計画の状態の行と索引を同じコミットで更新した |
| 残り | 人が確かめる項目に追加: AWS 管理の鍵 `aws/s3` のポリシーが検査のロールの復号を許すか（公式の資料でまだ確かめていない。GuardDuty の実環境の確認と一緒に行う）。本番の `apply` の前に、H-1 は直った |

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-02 | 初版（draft） | anthropic/claude-sonnet-5-5 |
| 2026-12-03 | W12 では実施せず、W13 の最初の Bolt の下書きとして残すと記録した | anthropic/claude-sonnet-5-5 |
| 2026-12-03 | 人の指示で計画を作った。W13 の CP-6 の決定を反映し、検証の結果・見積り 180 分・決まり 4・6 を足した。承認は CP-82-4・CP-82-5 | anthropic/claude-sonnet-5-5 |
| 2026-12-03 | 人の承認（CP-82-4・CP-82-5 は推奨のまま）を記録した | anthropic/claude-sonnet-5-5 |
| 2026-12-03 | 実装を終え、結果を書いた（報告は人の承認待ち）。層の規則の例外を人に諮った | anthropic/claude-sonnet-5-5 |
| 2026-12-03 | 人の承認（報告と ADR-027。推奨のまま）を記録した | anthropic/claude-sonnet-5-5 |
