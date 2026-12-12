---
type: Plan
title: "Bolt 97 計画 - 荷主の見積依頼の一覧（C-02）をページ分割する"
description: "SCL-04 の量で p95 14.8 秒だった荷主の運送依頼の一覧を、1 ページ 50 件のページ分割で PERF-01 に収める技術 Bolt（SP 0）の計画（#57）。"
tags: [plan]
status: draft
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-11T11:37:50Z }
---

# Bolt 97 計画 - 荷主の見積依頼の一覧（C-02）をページ分割する

[#57](https://github.com/k2works/practical-domain-driven-design-in-enterpris-application/issues/57)。手元の性能の基準値（[運用タスク手順書](../../operation/cargo-tracker/operation_tasks.md)の「負荷テスト」）で、荷主 A の 10,009 件を全件描画する `/customer/transport-requests` が 5 VU で p95 14.8 秒（PERF-01 の目標は p95 1.0 秒）だった。

**状態**: 計画は 2026-12-11 に承認された（human:kakimomokuri。「はい」。確認ポイント CP-1〜CP-5 は推奨のとおり）。

## 基本情報

| 項目 | 内容 |
| :--- | :--- |
| 単位 | 技術（性能の改善）。SP 0。画面・照会・マニュアルが変わる |
| 見積り | 約 4 時間（実測の根拠はない） |
| アプローチ | TDD。先に失敗するテストを書いて失敗を確かめる |

## 確認した事実

- 一覧は 2 つの照会を全件で呼ぶ: `TransportRequestRepository.findSummariesByShipper`（`ORDER BY 最初の提出時刻 DESC, 業務番号 DESC`、`LIMIT` なし）と `QuotationRepository.findLatestVisibleForShipper`（荷主の全依頼の最新の見積り）。
- `list.html` に「状態の絞り込みとページ分けは後の Bolt」のコメントがある。
- 前例: S-17 の `UndecidedRecordPage`（1 ページ 100 件、頁番号）。

## 確認ポイント（承認済み。推奨のとおり）

| # | 判断 | 決定 |
| :--- | :--- | :--- |
| CP-1 | 1 ページの件数 | 50 件 |
| CP-2 | 方式 | `OFFSET` の頁番号。並び（最初の提出時刻の新しい順、業務番号の新しい順）は変えない |
| CP-3 | 状態の絞り込み | この Bolt に含めない（UI 設計 C-02 の残り） |
| CP-4 | 新規ファイル | 頁の値の型とこの計画文書 |
| CP-5 | 変えないこと | スキーマ、認可、他社の依頼が見えない規則 |

## 計画

- [x] (1) 切り分け: 遅さが照会か描画か、2 つの照会のどちらかを、SCL-04 の量で測る。直す前の値を記録する
- [x] (2) テスト（先に書いて失敗を確かめる）: リポジトリの窓と総件数（他社を含まない）、見積りの照会の絞り込み、コントローラーの頁（範囲外の頁番号は丸める）
- [x] (3) 実装: 照会（`LIMIT`/`OFFSET` と件数）、頁の値、`page` 引数、`list.html` の頁の送り
- [x] (4) 再測定: 同じ条件（SCL-04、5 VU・60 秒）で p95 を測り、手順書と NFR に書く。p95 1.0 秒を満たさなければ止めて諮る
- [x] (5) 画面とマニュアル: UI のシナリオとキャプチャ、マニュアル 3.1 節、アクセシビリティ（頁の送りのラベル、`aria-current`）
- [x] (6) 品質ゲート: `./gradlew spotlessApply check checkstyleTest --continue --offline`、`uiTest` の該当分、`manual:build`、OKF の確認
- [x] (7) ほかの全件を描画する一覧の点検の結果を #57 に書く（直すのは別の Bolt）

## 完了条件（DoD）

- [x] SCL-04 の量で、荷主 A の一覧が p95 1.0 秒以内（手元の基準値として）
- [x] 他社の依頼が見えない・並びが変わらないことをテストで確かめた
- [x] マニュアルと画面のキャプチャが実装と一致している
- [x] 品質ゲートが成功し、OKF の検査が ERROR 0

## 結果

| 項目 | 結果 |
| :--- | :--- |
| 切り分け（SCL-04、荷主 A の 10,009 件） | DB の照会は 2 本で合計 12 ms（運送依頼の一覧 10 ms、最新の見積り 2 ms）。1 回の応答は 7.8〜9.3 秒、約 3 MB。残りは Java の組み立てと画面の描画 |
| 再測定（5 VU・60 秒、同じ条件） | p95 **125 ms**、p99 173 ms、失敗 0 %（0 / 275）。直す前は p95 14.8 秒、失敗 16.7 % |
| 範囲外の頁 | `page=201` は最後の頁、`page=abc` は 1 頁目で 200 |
| 品質ゲート | `spotlessApply check checkstyleTest` 成功（9 分 44 秒）。`uiTest` 578 件、失敗 0。OKF の検査は ERROR 0 |

### 実装

- 照会: `TransportRequestRepository.findSummariesByShipper(company, offset, limit)` と `countByShipper`（`LIMIT`/`OFFSET`）。見積りの照会 `findLatestVisibleForShipper(company, numbers)` はこの頁の業務番号だけに絞る。
- `TransportRequestQueryService.findPage(company, page)`（1 頁 50 件、範囲外は端の頁に丸める）と、頁の値 `TransportRequestPage`。
- コントローラー: `page` 引数（数字でない指定は 1 頁目）、画面: 頁の送り（`nav`、`aria-label`、`aria-current`、前の頁・次の頁。51 件以上のときだけ）。
- テスト: 頁の単体（4 件）、コントローラー（4 件追加）、リポジトリの窓と件数、見積りの絞り込み。先にテストを書き、コンパイルが通らない（赤）ことを確かめてから実装した。

### ほかの全件を描画する一覧の点検（#57 のやること）

上限（`LIMIT`/`FETCH FIRST`）がある: 通知、追跡記録、照会、有人案件、予約、利用者、取込の隔離。上限がない: 社内の経路設計案件一覧（S-05。`RoutingCaseMapper.selectSummaries`。担当企業の全状態の案件を全件）。直すのは別の Bolt。

### 計画と違った点

- 頁の送りを UI のシナリオでは確かめていない（51 件以上のデータが要る。コントローラーの単体で確かめ、手元の実アプリで頁 2 と範囲外を確かめた）。マニュアルのキャプチャは、開発データが 50 件以下で頁の送りが出ないので撮り直していない。
- 「状態の絞り込み」は含めていない（CP-3）。
