---
type: Plan
title: "Bolt 86 計画 - PostgreSQL の並行テストと移行の版の重複検査（W12 の C-1・C-6）"
description: "W13 の Bolt 86（技術、SP 0）の計画。停止の復旧と手動情報の登録、差異の対応と作り直し、同じ情報源の停止の開始が重なる場合を実 PostgreSQL で固定する並行テストを足し、Flyway の版の重複を CI で止める検査を足す。本体のコードは変えない。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-05T00:38:54Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-04T23:44:58Z }
  - { by: human:kakimomokuri, at: 2026-12-05T00:38:54Z }
---

# Bolt 86 計画 - PostgreSQL の並行テストと移行の版の重複検査（W12 の C-1・C-6）

[W13 計画](iteration_plan-W13.md)の Bolt 86（技術、SP 0、210 分の仮定）。W12 の[レビュー](../../review/cargo-tracker/w12_review_20261202.md)の C-1・C-6 に応える。本体のコードとスキーマは変えない。テストの追加と、版の重複を CI で止める検査だけ。

**状態**: **完了（2026-12-05。計画と結果を人が承認した）。**

## 調べて分かったこと（2026-12-04。ファイルを読んで確かめた）

| # | 事実 | 影響 |
| :--- | :--- | :--- |
| F-1 | 停止の復旧（`OutageService.end`）、手動情報の登録（`registerManualEntry`）、復旧照合の開始・作り直し（`ReconciliationService.start`）、差異の対応（`resolve`）、完了（`complete`）は、すべて停止の行を `FOR UPDATE` で押さえて始める（`OutageMapper.selectByIdForUpdate`）。同じ情報源の停止の開始は、一意の印（`DuplicateOpenOutageException`）で守る | 重なりは行ロックで直列になる設計。ところが、`externaldata` に `OverlappingTransactions` を使うテストがなく、直列になることも、後の操作が正しい拒否で終わることも、PostgreSQL で確かめていない（C-1） |
| F-2 | `OverlappingTransactions` は先の操作のコミットを止め、後の操作が先の行ロックを待つこと（`pg_blocking_pids`）を確かめてから先をコミットする。他の文脈（identity など）に前例が複数ある | 同じ補助で書ける。新しい仕組みは要らない |
| F-3 | Flyway の読み込み場所は `common` と `{vendor}`（h2 または postgresql）と callback、開発では `dev-data` も足す。同じ版が `h2` と `postgresql` にあるのは正当（3 件）。同じ場所の組の中の重複が、Flyway の検証で全部を落とす（Bolt 81 で起きた） | 検査は「場所の組ごとに版が一意」を見る。vendor 同士の同じ版は許す |

## 確認ポイント（承認が要る判断）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-86-1 | 【範囲】並行テストの組 | 4 組: (a) 復旧 × 手動情報の登録（どちらが先でも、後の操作が正しい拒否または記録で終わる）、(b) 停止の開始 × 開始（1 件だけ開き、もう 1 件は「すでに開いている」。`DuplicateOpenOutageException` の経路）、(c) 差異の対応 × 作り直し（対応が先なら作り直しは拒まれ対応が消えない）、(d) 差異の対応 × 完了（完了が先なら対応は拒まれ、対応が先なら完了は残りの差異で拒まれる） | 2 組だけ（W12 の指摘の 2 組）: 開始の一意の印と完了の経路は未検証のまま残る |
| CP-86-2 | 【スキーマ】版の重複の検査の範囲 | W13 計画の CP-4 のとおり、Gradle のテストで足す。場所の組（common+h2、common+postgresql、各組に dev-data）ごとに版の重複を検出する。採番の規則（時刻の付け方）は ADR にしない。決まりは `test_strategy` に 1 行足す | 検査を足さず決まりだけにする: Bolt 81 で守られなかった |
| CP-86-3 | 【進め方】赤の確かめ | 並行テストは、`FOR UPDATE` を外す突然変異で失敗することを確かめる。版の検査は、重複する版のファイルを一時的に置いて失敗することを確かめてから消す。実装の後に書かず、テストを先に書いて失敗（または突然変異での失敗）を見る | — |
| CP-86-4 | 【外部の操作】push | この承認に push と GitHub への書き込みを含めない | — |

## 計画（承認の後に実行）

- [ ] (1) 版の重複の検査のテスト `FlywayMigrationVersionTest` を先に書く。重複する版のファイルを一時的に置いて失敗を確かめ、消して通す
- [ ] (2) 並行テスト `OutageOverlappingIntegrationTest`（`externaldata`、`@SpringBootTest` と Testcontainers、`OverlappingTransactions`）を CP-86-1 の (a)〜(d) について書く。まず通ることを確かめ、`selectByIdForUpdate` の `FOR UPDATE` を一時的に外して失敗することを確かめ、戻す
- [ ] (3) `test_strategy` に、並行テストの方針（どの操作の組を実 PostgreSQL で重ねたか）と、版の採番の決まり（足す前に `ls` で確かめる。重複は CI のテストが止める）を足す
- [ ] (4) 古い記述の検索（決まり 1）。状態の行と索引を同じコミットで更新する（決まり 6）。フルゲート（`check`・`documentationTest`・`uiTest`）と `manual:build`
- [ ] (5) 結果を計画書に書き、承認を取ってコミットする。SonarQube は W13 の締め（Bolt 87）で流す

マニュアルは、画面・振る舞いが変わらないので更新しない。

## 検証の結果（2026-12-04）

| 検証 | 結果 |
| :--- | :--- |
| `validating-iteration-plan` | 対応するユーザーストーリーはない（技術 Bolt）。C-1・C-6 は W12 の完了報告書の持ち越しと W13 計画の議題 4・CP-4 に対応する |
| `validating-design` | 本体のコード・スキーマ・設計は変えない。ADR は足さない（CP-86-2）。W12 の Bolt 77〜79 の停止・復旧照合の設計を踏襲する |

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | 並行テストが不安定（待ちの判定の揺れ） | `OverlappingTransactions` の `pg_blocking_pids` で待ちを見る（時間に頼らない）。前例の使い方に合わせる |
| R-2 | 突然変異で `FOR UPDATE` を外しても失敗しない（検査が空振り） | その場合は、重なりの組み立てを直す。失敗するまで「通った」と数えない |
| R-3 | 版の検査が正当な vendor 別の同じ版を誤検出する | 場所の組ごとに見る（F-3）。h2 と postgresql の同じ版 3 件が通ることを確かめる |

## 完了条件（DoD）

- [ ] CP-86-1 の 4 組の並行テストが PostgreSQL で通り、`FOR UPDATE` を外すと失敗する
- [ ] 版の重複を検出するテストが通り、重複するファイルを置くと失敗する
- [ ] 古い記述を検索して直した。`test_strategy` を更新した。状態の行と索引を同じコミットで更新した
- [ ] `check`・`documentationTest`・`uiTest` が成功する。`manual:build` が成功する

## 結果（2026-12-05。承認済み、human:kakimomokuri）

| 項目 | 結果 |
| :--- | :--- |
| C-6 版の重複検査 | `FlywayMigrationVersionTest`（3 件）。読み込む場所の組（common＋h2／postgresql＋dev-data）ごとに版の重複を検出する。重複する版のファイルを一時的に置くと postgresql の組が失敗し（赤）、消すと通る。h2 と postgresql の同じ版 3 件は許す |
| C-1 並行テスト | `OutageOverlappingIntegrationTest` 7 件（PostgreSQL）。復旧と登録（両方向）、停止の開始どうし、差異の対応と作り直し（両方向）、差異の対応と完了、完了と差異の対応。`OverlappingTransactions` で後の操作が先のロックを待つことを確かめてから先をコミットする |
| 赤の確認 | 並行テストは、`OutageMapper.selectByIdForUpdate` の `FOR UPDATE` を外す突然変異で 6 件が失敗した（停止の開始どうしは一意の印で守るので対象外）。戻した。テストを先に書いた後に通ることを確かめた（本体は変えていないので、最初から通る） |
| 品質ゲート | `check` 7419 件・失敗 0、`uiTest` 560 件・失敗 0、`documentationTest` 13 件・失敗 0。`manual:build` 成功 |
| 文書 | `test_strategy` に重なりのテストの方針と版の採番の決まりを足した。マニュアルは振る舞いが変わらないので更新なし |
| 本体の変更 | なし（スキーマ・コードとも）。ADR なし（CP-86-2） |
| 見積り | 210 分の仮定に対し実績は未計測。SonarQube は W13 の締め（Bolt 87）で流す |

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-04 | 初版（draft。CP-86-1〜4 は承認待ち） | anthropic/claude-sonnet-5-5 |
| 2026-12-04 | 人の承認（CP-86-1〜4 は推奨のまま）を記録した | anthropic/claude-sonnet-5-5 |
