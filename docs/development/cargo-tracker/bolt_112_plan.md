---
type: Plan
title: "Bolt 112 計画 - 依存の更新（Dependabot #60〜#67・#69・#70）"
description: "Release 1.2 の 2 番目の Bolt。Gradle の依存と GitHub Actions の更新を develop で取り込み、公開から 2 週間たたない版は待ち、SHA で固定していないワークフローは固定する。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-19T02:10:45Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-19T00:39:54Z }
---

# Bolt 112 計画 - 依存の更新（Dependabot #60〜#67・#69・#70）

[リリース計画](release_plan.md)の Release 1.2 の 2 番目の Bolt。

**状態**: 確認ポイント CP-112-1〜4 は推奨のまま承認済み（2026-12-19、human:kakimomokuri の「承認」）。下の表は承認した内容。

## ゴール

1. 公開から 2 週間以上たった更新を `develop` に取り込み、品質ゲートと CI を通す。
2. まだ 2 週間たたない版は、取り込める日を残す。
3. 触るワークフローの GitHub Actions を、コミットの SHA で固定する。

Spring Boot 4.2（#68）は Bolt 113 で扱います。

## 調べたこと（2026-12-19）

| PR | 対象 | 版 | 公開日 | 2 週間 | CI の結果（PR） |
| :--- | :--- | :--- | :--- | :--- | :--- |
| #62 | Playwright | 1.63.0 → 1.65.2 | 2026-12-01 | 満たす | check・ui 成功 |
| #65 | Bootstrap | 5.3.8 → 5.3.9 | 2026-11-11 | 満たす | check・ui 成功 |
| #69 | SpotBugs の Gradle プラグイン | 6.5.12 → 6.5.15 | 2026-11-26 | 満たす | check・ui 成功 |
| #70 | AWS SDK の S3 | 2.59.2 → 2.60.4 | 2026-12-10 | **満たさない（12-24 から）** | check・ui 成功 |
| #64 | upload-artifact | 7.0.1 → 7.0.2 | 2026-10-07 | 満たす | check・ui 成功 |
| #67 | amazon-ecr-login | 2.1.7 → 2.2.1 | 2026-12-11 | **満たさない（12-25 から）** | 確認のジョブなし |
| #66 | checkout | v4 → v7（7.0.1） | 2026-07-20 | 満たす | 確認のジョブなし |
| #63 | setup-node | v4 → v7（7.2.0） | 2026-12-02 | 満たす | 確認のジョブなし |
| #60 | docker/metadata-action | v5 → v6（6.2.0） | 2026-07-02 | 満たす | 確認のジョブなし |
| #61 | docker/build-push-action | v5 → v7（7.4.0） | 2026-09-15 | 満たす | 確認のジョブなし |

- #60・#61・#63・#66 が変える `docker-publish.yml` と `mkdocs.yml` は、PR では動きません。**PR に緑の印があっても、確かめたことになりません。**
- この 2 つのワークフローは、Actions をタグ（`@v4` など）で指定しています。ほかの cargo-tracker のワークフローは SHA で固定しています。
- `mkdocs.yml` は `develop` への push で動きます。`docker-publish.yml` はタグの push か手動の起動だけで、動かすと ghcr.io にイメージを公開します。
- すべての PR の宛先は `main` です。

## 確認ポイント（この計画の承認で決めること）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-112-1 | 取り込み方 | PR はマージせず、同じ変更を `develop` に入れる（開発は `develop`）。`main` に入った後に、PR が自動で閉じることを確かめる | PR を `main` にマージして `develop` に戻す |
| CP-112-2 | 2 週間たたない版（#67・#70） | この Bolt では入れない。12-25 以降の次の PR の作成（`develop` → `main`）の前に入れる | 待たずに入れる（規則の例外） |
| CP-112-3 | SHA の固定 | `docker-publish.yml` と `mkdocs.yml` の全部の Actions を SHA で固定する。PR のない Actions は版を上げない | 版を上げるだけで、タグのままにする |
| CP-112-4 | `docker-publish.yml` の確かめ方 | `actionlint` と、各 Action の変更点（入力の廃止、Node 24）の確認までにする。公開は起こさず、**実行では未確認**と残す | 手動で起動して確かめる（ghcr.io にイメージが公開される） |

## 計画（承認の後に実行）

- [x] (1) Gradle の依存（Playwright、Bootstrap、SpotBugs）を 1 つずつ上げる。テンプレートが Bootstrap の版を含むパスで参照していないかを確かめる
- [x] (2) 品質ゲート（`spotlessApply check checkstyleTest`）と `uiTest` を手元で通す。技術スタック（`docs/design/cargo-tracker/tech_stack.md`）の版の表を直す
- [x] (3) `cargo-tracker-ci.yml` の upload-artifact を上げる。`mkdocs.yml` と `docker-publish.yml` を上げて SHA で固定する。`actionlint` を通す
- [x] (4) コミットの承認を受ける。push の指示を受けて、CI（cargo-tracker CI、Deploy MkDocs）の成功を確かめる
- [x] (5) #67・#70 に、取り込める日をコメントする。`okf:check`、計画の結果

`main` へのマージは、この Bolt に含めません。

## 完了条件

- #62・#63・#64・#65・#66・#69・#60・#61 の版が `develop` にあり、品質ゲートと CI が成功している。
- `docker-publish.yml`・`mkdocs.yml` の Actions が SHA で固定されている。
- #67・#70 は、取り込める日が PR に残っている。
- `okf:check` が ERROR 0。

## リスク

| リスク | 対策 |
| :--- | :--- |
| Playwright の更新でブラウザの版が変わり、UI のシナリオが落ちる | 1 つずつ上げて、落ちた依存を特定する。直せなければ、その依存を外して理由を残す |
| `docker-publish.yml` が次のタグの push で失敗する | 実行では未確認と残す。失敗しても、アプリの配備には使わないワークフロー |
| `mkdocs.yml` の更新で公開が失敗する | push の直後に結果を確かめ、失敗したら戻す |

## 結果（2026-12-19。(1)〜(3)）

- Playwright 1.65.2、Bootstrap 5.3.9、SpotBugs プラグイン 6.5.15 に上げた。テンプレートは Bootstrap を版のないパスで参照していた。
- (1) の「1 つずつ上げる」は守らず、3 つをまとめて上げた。ゲートが成功したので、切り分けは要らなかった。
- `playwrightInstall spotlessApply check checkstyleTest uiTest` は成功（34 分 58 秒）。テスト 7,936 件で失敗 0、スキップ 1。UI は 286 件を実行して失敗 0（ほかの 286 件は組分けの対象外としてスキップ）。
- upload-artifact 7.0.2 と、`mkdocs.yml`・`docker-publish.yml` の SHA の固定をした。`actionlint` の指摘は、`docker-publish.yml` の既存のシェルスクリプトへの shellcheck（info と style）だけで、直していない。shellcheck を除くと指摘はない。
- ワークフローは、まだ CI で動かしていない。`docker-publish.yml` は実行では未確認（CP-112-4）。
- (4)(5): `f55d72eb34` を push し、cargo-tracker CI（check、ui 2 件、deploy-demo）と Deploy MkDocs が成功した。#67・#70 に取り込める日をコメントした。#60〜#66・#69 の PR は、`main` に入った後に自動で閉じることを確かめる（未確認）。
