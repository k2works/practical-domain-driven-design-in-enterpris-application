---
type: Plan
title: "Bolt 113 計画 - Spring Boot 4.2 への更新（#68）"
description: "Release 1.2 の 3 番目の Bolt。Spring Boot を 4.1.3 から 4.2.0 に、Spring Modulith を 2.1.1 から 2.2.0 に上げ、動きの変わる点を確かめる。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-19T02:10:45Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-19T02:10:47Z }
---

# Bolt 113 計画 - Spring Boot 4.2 への更新（#68）

[リリース計画](release_plan.md)の Release 1.2 の 3 番目の Bolt。

**状態**: 確認ポイント CP-113-1〜3 は推奨のまま承認済み（2026-12-19、human:kakimomokuri の「承認」）。下の表は承認した内容。

## ゴール

Spring Boot 4.2 で品質ゲート、CI、デモ環境への配備が成功し、動きが変わった点が分かっている状態にする。

## 調べたこと（2026-12-19）

| 対象 | 事実 |
| :--- | :--- |
| 版と公開日 | Spring Boot 4.2.0 は 2026-11-19（2 週間を満たす）。4.2.1 は 2026-12-17（満たさない。12-31 から）。Spring Modulith 2.2.0 は 2026-11-19 |
| PR #68 の CI | 4.2.0 と Modulith 2.1.1 の組で、check と ui が成功（`main` を基準） |
| 版を指定している依存 | MyBatis の starter は 4.1.0 が最新。Modulith は Dependabot の PR がない |
| 廃止・移動した設定と API | `server.forward-headers-strategy`、`server.tomcat.*` のリダイレクトの設定、`spring.mvc.pathmatch.matching-strategy`、`ignored-meters`、`RestTemplate` 系、`MeterRegistry`、`bootBuildImage` は、アプリ、テスト、Terraform、ワークフローで使っていない（語の検索） |
| 動きが変わる点 | 相対リダイレクトが既定になる（`Location` ヘッダーが変わりうる）。`X-Forwarded-Prefix` は既定で無視する |
| 管理される版 | Spring Framework 7.1、Spring Security 7.2、Spring Session 4.2、Flyway 12.11、HikariCP 7.1 など。今の版との差は、ステップ 1 で出す |

出典は [Spring Boot 4.2 のリリースノート](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.2-Release-Notes)です。**読めたのは廃止の節の途中まで**で、設定の変更一覧は読んでいません。

## 確認ポイント（この計画の承認で決めること）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-113-1 | 上げる版 | 4.2.0。4.2.1 は 12-31 以降の Dependabot の PR で入れる | 4.2.1 まで待つ（Bolt 113 を後に回す） |
| CP-113-2 | Spring Modulith | 同じ Bolt で 2.2.0 に上げる（Boot 4.2 に対応する版） | 2.1.1 のまま |
| CP-113-3 | DB に置いた session | セキュリティの版が上がり、古い session を読めない可能性がある。本番の利用者はいないので対策は作らず、デモ環境で配備の後のログインを確かめる | 配備の手順に session の表の消去を足す |

## 計画（承認の後に実行）

- [ ] (1) 更新の前後で `runtimeClasspath` の解決した版を出して、差を記録する
- [ ] (2) 廃止の節の残りと設定の変更一覧を読み、当てはまる項目があれば計画に足す
- [ ] (3) Spring Boot を 4.2.0、Modulith を 2.2.0 に上げる。コンパイルと非推奨の警告を確かめる
- [ ] (4) 品質ゲート（`spotlessApply check checkstyleTest`）と `uiTest` を手元で通す。技術スタックの版の表を直す
- [ ] (5) コミットと push の承認を受ける。CI の成功と、デモ環境の配備の後のログインを確かめる
- [ ] (6) `okf:check`、計画の結果

落ちたテストは、原因を示してから直します。設定で以前の動きに戻す場合と、アプリのコードの構造を変える場合は、先に承認を受けます。

## 完了条件

- 4.2.0 と 2.2.0 が `develop` にあり、品質ゲートと CI が成功している。
- デモ環境で、配備の後にログインできる。
- 版の差が記録されている。
- `okf:check` が ERROR 0。

## リスク

| リスク | 対策 |
| :--- | :--- |
| 相対リダイレクトで、画面の遷移やテストが変わる | UI のシナリオとデモ環境で確かめる。結果は Bolt 114 の Host の確認（#49）にも使う |
| Flyway や HikariCP の版の上がりで、起動や接続の動きが変わる | Testcontainers の統合テストとデモ環境の配備で確かめる。実環境（AWS）では未確認と残す |
| Modulith の版の上がりで、イベントの発行の表の形が変わる | リリースノートを (2) で読み、スキーマの変更が要る場合は止めて承認を受ける |
