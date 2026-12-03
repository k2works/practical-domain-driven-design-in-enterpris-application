---
type: ADR
title: "ADR-027: ステージング・本番かの判定は 1 か所にまとめ、起動時の守りが共通に使う"
description: "起動時の 4 つの守りは、ステージング・本番かの判定を platform.environment の 1 か所から使います。判定はプロファイル、または環境の名前のどちらかが当たれば当てはまります。"
tags: [adr]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-03T09:30:12Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-03T09:30:12Z }
---

# ADR-027: ステージング・本番かの判定は 1 か所にまとめ、起動時の守りが共通に使う

起動時の 4 つの守り（書類の保存・メール・公開の URL・dev だけの設定）は、ステージング・本番かの判定を `platform.environment.DeploymentEnvironment` の 1 か所から使います。プロファイルが `staging`・`prod`・`production` のどれか、**または**環境の名前（`cargotracker.deployment.environment`）が `staging`・`production` なら、ステージング・本番とみなします。

日付: 2026-12-03

## ステータス

承認（2026-12-03、human:kakimomokuri。[Bolt 82 計画](../../development/cargo-tracker/bolt_82_plan.md) の CP-82-1・CP-82-4。判定の方式は [W13 計画](../../development/cargo-tracker/iteration_plan-W13.md) の CP-6 で、層の規則の例外は 2026-12-03 に人が承認。文面も Bolt 82 の報告と一緒に承認）

## コンテキスト

- 4 つの守りは、プロファイルが `staging | prod` かだけを見ていました。Terraform の本番の既定は `spring_profile=production` なので、本番の既定のままでは守りがすべて外れていました（W12 の週全体レビューの H-1）。外れると、書類の保存が S3 でなくローカル（検査の状態は既定で検査済み）になり、検査を素通りします。
- 環境の名前（`deployment_environment`）は Terraform が `staging`・`production` で渡します。名前のない起動（`bootRun`・テスト・Heroku のデモ）は、ローカルとして扱ってきました。
- `platform` の層の規則は、コンテキストからの参照を、画面の表示の部品（`platform.web`）だけに許していました。

## 選択肢

| 案 | 内容 | 利点 | 欠点 |
| :--- | :--- | :--- | :--- |
| A（推奨） | 共通の判定を 1 か所に作り、プロファイルまたは環境の名前のどちらかが当たればステージング・本番とみなす | 名前の食い違いが 1 か所で直る。片方が外れても守りが外れない | `platform` の規則に例外を足す |
| B | 判定を環境の名前だけにする | 単純 | プロファイル名だけで起動した場合に守りが外れる |
| C | ローカルを許す側を `dev`・`test` に名指しし、それ以外は S3 を求める | 知らない名前も安全側 | プロファイルなしの起動（テスト、一部の `bootRun`）が止まる |
| D | Terraform の既定を `prod` に変える | アプリを変えない | アプリ側の判定が弱いまま残る |

## 決定

**A。**

| # | 決定 |
| :--- | :--- |
| 1 | 判定は `platform.environment.DeploymentEnvironment.isStagingOrProduction(有効なプロファイル, 環境の名前)`。プロファイルが `staging`・`prod`・`production`、または環境の名前が `staging`・`production` なら当てはまる。`dev` と併用していても当てはまる（安全側） |
| 2 | 入力は素の値（プロファイルの配列と環境の名前）にする。`platform` が Spring の型に依存しない規則を変えないため |
| 3 | 4 つの守りは、この判定だけを使う。ほかの名前の一覧を持たない |
| 4 | 層の規則の例外: `platform.environment` は、各コンテキストの `infrastructure` の層からだけ参照できる（`platform.web` の例外と同じ形。`LayerArchitectureTest`）。`allowedDependencies` に `platform :: environment` を足す |
| 5 | Terraform の既定値は変えない。名前を足すときは、`DeploymentEnvironmentTest` の一覧と Terraform の既定値を同時に直す（W12 の決まり 4） |

## 影響

- 本番の既定（`production`）でも、書類の保存は S3 を求め、メールは SMTP を、公開の URL は https を求め、dev だけの設定の混入は起動を止めます。
- ステージング・本番のタスク定義は、すでにバケット・SMTP・https の URL を渡す前提です（Bolt 33・60）。足りない設定は起動の失敗で分かります。
- 新しい守りを足すときは、この判定を使います。`Profiles.of("staging | prod")` のような個別の式を足さないでください。
- `DevProfileGuard`（環境の名前で dev を拒む）は、別の判定のまま残します（「dev を許す名前」の一覧で、向きが逆のため）。
