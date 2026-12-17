---
type: Plan
title: "Bolt 83 計画 - 再設計要の経路について再設計を始める（US-08 AC3）"
description: "W13 の Bolt 83（機能、SP 0、280 分）の計画。再設計要の確定経路について、予約を維持したまま、旧情報版と不適合理由を再設計条件として引き継ぐ新しい作成中の経路版を作る。route_version に新旧関係と再設計条件の列を足すスキーマの変更と、S-08 の入口（認可）を含む。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-03T11:03:53Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-03T09:41:50Z }
  - { by: human:kakimomokuri, at: 2026-12-03T11:04:00Z }
---

# Bolt 83 計画 - 再設計要の経路について再設計を始める（US-08 AC3）

[W13 計画](iteration_plan-W13.md)の Bolt 83。US-08 の受入条件 3（Given 外部情報更新により確定経路が再設計要、When 再設計を開始する、Then 予約を維持したまま参照した旧情報版と不適合理由が再設計条件として引き継がれる）を満たす。新候補の算出と確定は Bolt 84、候補なしの引き継ぎは Bolt 85。SP は 0（US-08 の 8 SP は Bolt 85 で数える）。

**状態**: **完了（2026-12-03、報告は human:kakimomokuri が承認。push はしない）。**計画は承認済み（2026-12-03、human:kakimomokuri。CP-83-1〜CP-83-5 は推奨のまま）。結果は下の「実施の結果」。

## 調べて分かったこと（2026-12-03。ファイルを読んで確かめた）

| # | 事実 | 影響 |
| :--- | :--- | :--- |
| F-1 | 経路版の状態 `REDESIGN_REQUIRED`・`SUPERSEDED`、再設計要の記録（`RedesignRecord`: 時刻と理由の区分）、理由の区分（`RedesignReasonCode`）は **すでにある**（Bolt 37d。`route_version.redesign_required_at`・`redesign_reasons`）。W13 計画の確認は「`previous_route_version_no`・`redesign_cause` が移行にない」までで、これは今も正しい | 足すのは新旧関係の列と再設計条件だけ。再設計要にする側（`evaluateConfirmedRoute`）は変えない |
| F-2 | `RouteRedesignRequired` のイベントは、不適合の理由と、確定した候補の各区間の**情報版**（`Leg::infoVersion`）を載せる。旧情報版は確定の記録の候補の区間に残る | AC3 の「参照した旧情報版」は、確定の記録の区間から取り出せる。新しく保存する元データはない |
| F-3 | `RoutingCase` の経路版は一覧で持ち、`routeVersion()` は最新の版を返す。`calculateCandidates`・`confirm`・`evaluateConfirmedRoute` は最新の版を見る。再設計要の版が最新のとき、`evaluateConfirmedRoute` は `CONFIRMED` でないので何もしない | 新しい作成中の版を足すと、最新が新しい版になる。確定済みの版を探す `confirmedRouteVersion()` と見積りの割当ての読み手への影響は、テストで確かめる（R-1） |
| F-4 | 見積りには、経路版が再設計要になったとき印が付く（Bolt 37e・37e2、`RouteRedesignMarking`）。予約は、再設計要の経路の見積りを使えない（`QuotationBookability`）。AC3 の「予約を維持」は、**予約の行・状態を変えない**こと | この Bolt は予約と見積りを書き換えない。再設計の開始で見積りの印を外さない（外すのは新しい版の割当て。Bolt 84） |
| F-5 | データモデルは `route_version` に `previous_route_version_no : INTEGER`（US-08）と `redesign_cause : VARCHAR(4000)`（US-08）を設計している（412・413 行）。経路設計の画面は `/staff/routing-cases/**`（S-05 一覧、S-06 詳細と候補の算出、S-07 確定） | 設計どおりに足す。S-08 の URL は ui_design にまだ書かれていない（R-3） |
| F-6 | 移行の版は、最後が `V20261203100000`（Bolt 82）。`common`・`postgresql`・`h2` で重ならない版を、足す前に `ls` で確かめる | 決まり（W12 の Bolt 81 の教訓） |

## 確認ポイント（承認が要る判断）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-83-1（決定済み） | 【スキーマ】新旧関係と再設計条件の持ち方（W13 の CP-3） | **設計どおり、`route_version` に `previous_route_version_no`（INTEGER、NULL 可）と `redesign_cause`（VARCHAR(4000)、NULL 可）を足す（新しい移行。共通）。** 新しい版の行にだけ値を持たせる。旧版の行は書き換えない。外部キー（`routing_case_id`・`previous_route_version_no`）→ 同じ案件の `route_version`、CHECK（前の版の番号は自分より小さい、両方そろって空かそろって値）。`redesign_cause` は、理由の区分と、参照した旧情報版（航海番号と版）を読める 1 つの文字列にする | 別の表に再設計の履歴を持つ: 設計（data_model）と食い違い、見積りの表の列との関係が増える。変更根拠を監査記録だけに残す: 経路版から読めず、AC1（新旧関係と変更根拠を伴う新経路版）を満たせない |
| CP-83-2（決定済み） | 【認可】再設計を始める操作の権限と条件 | **経路設計者だけ**（S-06・S-07 と同じ `/staff/routing-cases/**` の既存の規則。ほかのロールは拒否し、拒否は監査に残る既存の仕組みのまま）。始められるのは、案件の最新の版が **再設計要**のときだけ。すでに作成中の再設計の版があれば始めない（二重に始めない）。案件は楽観ロックの版で守る | 経路設計者に加えて営業担当者にも許す: 設計（UC-08 の主アクターは経路設計者）に反する。条件を付けず、いつでも作成中の版を足せる: 確定済みの版を残したまま作成中の版が増える |
| CP-83-3（決定済み） | 【振る舞い】開始の結果 | **旧版（再設計要）の行は変えない。新しい作成中の版（`DRAFT`、版番号は次の番号）を足し、`previous_route_version_no` と `redesign_cause` を持たせる。** 予約・見積り・実績は変えず、通知も出さない。旧版が旧版（`SUPERSEDED`）になるのは新しい版の確定（Bolt 84）。再設計の条件として、案件の経路仕様（出発地・目的地・期限）は引き継ぐ | 開始で旧版を旧版にする: 新候補が見つからないとき（AC4）旧版が確定から外れたままで、保持できない。開始を外部へ通知する: UC-08 の通知は MVP では手動連絡まで（A-4） |
| CP-83-4（決定済み） | 【進め方】画面と文書 | **S-08 の入口を、S-05 の一覧の「再設計要」の行と S-06（再設計要の案件）の「再設計を始める」から開く。** URL は `GET /staff/routing-cases/{案件番号}/redesign`（再設計条件の表示）と `POST /staff/routing-cases/{案件番号}/redesign`（開始）。ユーザーマニュアルの該当節を、この Bolt で更新する（後の Bolt に送らない）。S-08 の URL を `ui_design.md` に足す | 画面を Bolt 84 に回す: マニュアルを後の Bolt に送ることになる（決まり）。S-06 の中に開始のボタンだけ置く: S-08（再設計条件の表示）を作る場所がない |
| CP-83-5（決定済み） | 【外部の操作】push | この承認に push と GitHub への書き込みを含めない。`apps/cargo-tracker/**` を含むので、push すると `deploy-demo` が動く | — |

## 計画（承認の後に実行。アウトサイドイン）

- [x] (1) 受入シナリオ `@US-08-AC3` を先に書いて失敗を確かめる（再設計要の確定経路がある案件で、経路設計者が再設計を始めると、新しい作成中の版ができ、旧版の理由と旧情報版が再設計条件に残り、予約・見積りは変わらない）。Cucumber の日本語。画面を伴うので `@ui` のシナリオと、権限（経路設計者以外は拒否）、再設計要でない案件・二重の開始の拒否を足す
- [x] (2) 画面と入口のテスト（WebMvc）を先に書いて失敗を確かめる: `GET`・`POST /staff/routing-cases/{番号}/redesign`、S-05 の「再設計要」の行と S-06 の入口、認可
- [x] (3) 集約のテストを先に書く: `RoutingCase.startRedesign(...)`（再設計要のときだけ。二重の開始の拒否。旧版は変えない。新しい版の番号・前の版・再設計条件。経路仕様の引き継ぎ）→ 実装
- [x] (4) 保存のテスト（PostgreSQL の統合テスト）を先に書く → 移行（足す前に版の重なりを `ls`）と mapper。新旧関係の外部キーと CHECK を確かめる。`SchemaCommentIntegrationTest`（日本語名のコメント）、`AppendOnlyGrantIntegrationTest`（印の要否。経路版は追記専用でない）
- [x] (5) アプリケーションサービス（`startRedesign` のコマンド）と、画面（S-08 の表示と開始）を実装して (1)(2) を通す。`ArchitectureTest`、`LivingGlossaryConsistencyTest`、Checkstyle（複雑さ 10 以下）を確かめる
- [x] (6) 古い記述の検索（決まり 1）: 「再設計」を「まだありません」と書くマニュアル・画面・テストの期待を `grep` で探して直す。ユーザーマニュアル（該当節と画面キャプチャ）を更新する
- [x] (7) `data_model.md`（列の実装済み）、`ui_design.md`（S-08 の URL）、`test_strategy.md`（US-08 の行）、`domain_model.md`（再設計の開始）を更新する。この計画の状態の行と索引を同じコミットで更新する（決まり 6）。全部の品質ゲートを流して、この計画に結果を書く

見積りは 280 分（[W13 計画](iteration_plan-W13.md)のとおり。実測がなく仮定。内訳: (1)(2) 60、(3) 45、(4) 50、(5) 55、(6) 35、(7) 35）。マニュアルは直す（画面と操作が変わるため）。超える見込みのとき（R-1）は、(6)(7) の一部を 83-1 に分ける。

## 検証の結果（2026-12-03）

| 検証 | 結果 |
| :--- | :--- |
| `validating-iteration-plan`（ストーリー・ユースケース・設計との突き合わせ） | US-08 AC3 の「再設計条件として引き継がれる」の中身（旧情報版と不適合理由）は、F-2 のとおりコードにある。UC-08 の手順 2（旧経路版を固定し、再設計条件を記録する）は、CP-83-3 の「旧版を変えず、新しい版に条件を持たせる」で満たす。data_model の列は CP-83-1 のとおり設計済み。ui_design の S-08 は画面の一覧に名前だけで、URL・項目がない（R-3）ので、この Bolt で足す |
| 軸 A（開発戦略） | W13 は終盤・アウトサイドイン。受入シナリオと画面のテストから入り、集約・保存へ下りる |
| 軸 B（設計トピック） | `route_version` の 2 列、S-08 の URL・項目、`RoutingCase` の再設計の開始、test_strategy の US-08 の行を更新する。ADR は足さない（設計の変更でなく、設計済みの列の実装） |
| 軸 C（過去計画の連続性） | 経路設計の画面の URL の形（`/staff/routing-cases/{案件番号}/…`）と、案件の楽観ロック・認可・拒否の監査は Bolt 17・19・37 の前例に合わせる。経路版の移行の命名は `add_route_version_redesign_record`（Bolt 37d）に合わせる。W12 の決まり 4〜6 は、決まり 4（環境名）は対象外、決まり 5（Sonar）は Bolt 84 の後、決まり 6（状態の行と索引）は完了条件に入れた |

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | 280 分を超える（画面・保存・認可・マニュアルが 1 本に入る） | (1)〜(5) を先に終え、(6)(7) の一部を 83-1 に分けられるようにする。分けたときは計画と索引を直す |
| R-2 | 最新の版が作成中の版になることで、確定済みの版を読む処理（見積りの割当て、見積りの印、実績の経路の読み手）が、再設計要の版を見失う | (3) の集約のテストと、(1) の受入シナリオで、再設計の開始の後も、旧版の確定の記録と見積りの印が変わらないことを確かめる。見失う読み手があれば、止まって諮る |
| R-3 | S-08 の URL と項目が ui_design にない | この Bolt の (7) で足す。画面の項目は、再設計条件（理由の区分、旧情報版、旧版の番号、予約の番号）の表示と「再設計を始める」に絞る |
| R-4 | 移行の版が重なる | F-6 のとおり、足す前に `ls` で確かめる |

## 完了条件（DoD）

- [x] 再設計要の確定経路について、経路設計者が再設計を始められ、新しい作成中の版に前の版の番号と再設計条件（理由・旧情報版）が残る（受入シナリオ `@US-08-AC3`）
- [x] 旧版の行、予約、見積り、実績は変わらない（テストで確かめた）
- [x] 経路設計者以外、再設計要でない案件、すでに再設計を始めた案件は拒否される
- [x] 新旧関係と再設計条件の移行が PostgreSQL のテストを通る
- [x] 古い記述を検索して直した（決まり 1）。ユーザーマニュアルを更新した
- [x] 計画の「状態」の行と索引を、同じコミットで更新した（決まり 6）
- [x] `check`・`documentationTest`・`uiTest` が成功する（`./gradlew spotlessApply check documentationTest uiTest --continue --offline`、`npx gulp manual:build`）

## 実施の結果（2026-12-03）

| 項目 | 結果 |
| :--- | :--- |
| 受入シナリオ `@US-08-AC3`（`start_redesign.feature`） | 4 本が成功（開始、再設計要でない案件の拒否、経路設計者以外の拒否、二重の開始の拒否）。画面の層は `manual_screenshots.feature` の 1 本に開始の操作を足して、画面のアクセシビリティの確認まで通した |
| 集約・値オブジェクト | `RoutingCase.startRedesign`、`RedesignOrigin`、`RedesignCondition`（直列化と読み戻し）、`RedesignStartRejectionReason`。旧版の行は変えず、新しい作成中の版（`DRAFT`）を足す |
| 保存 | 移行 `V20261203110000__add_route_version_redesign_origin.sql`（`previous_route_version_no`・`redesign_cause`、CHECK `ck_route_version_origin`、外部キー `fk_route_version_previous`）。PostgreSQL の統合テストで、新しい版の行の追加、読み戻し、旧版が変わらないこと、案件一覧が作成中を示すこと、CHECK の拒否を確かめた。`SchemaCommentIntegrationTest`・`AppendOnlyGrantIntegrationTest` は成功 |
| 画面 S-08 | `GET`・`POST /staff/routing-cases/{番号}/redesign`。S-06 の再設計要の欄に「再設計を始める」、再設計を始めた版に由来と引き継いだ理由。WebMvc テストで、表示・拒否の全理由の文言・競合・404・範囲の外の記録を確かめた |
| 古い記述（決まり 1） | 「再設計の操作は今後の更新で入れます」「担当営業が荷主に新しい見積依頼を出すよう案内します」（S-06・S-07 の文言）を `grep` で探し、画面・テスト・UI 設計・マニュアル 8 章・付録 B・用語集を直した。見積り・予約の側（6・7 章、付録 B の見積りの拒否）は、見積りへの反映と案件を終える操作が入るまでの運用の決まりとして残し、言い回しだけ合わせた |
| マニュアル | 8.4「経路の再設計」を足し、画面キャプチャ 2 枚（`08-redesign`、`08-routing-case-redesign-started`）と、変えた 1 枚（`08-routing-case-redesign-required`）。`manualScreenshots` は絞り込みが効かず全画面を撮り直したので、変わっていない画像は元に戻した |
| 設計書 | `data_model.md`（列と制約）、`ui_design.md`（S-08 の URL・項目と文言の変更）、`domain_model.md`（状態遷移・操作・用語集 2 行）、`test_strategy.md`（US-08 の行） |
| 品質ゲート | `./gradlew spotlessApply check documentationTest uiTest --continue --offline` は 34 分 50 秒。落ちたのは `LivingGlossaryConsistencyTest`（新しい値オブジェクトが用語集になかった）の 1 件だけで、用語集に 2 行を足して `documentationTest` が成功。ほかは成功。`npx gulp manual:build` 成功、`okf_check` は ERROR 0 / WARN 11 |
| 見積りの差 | 見積り 280 分に対し、実績は測っていない（背景の品質ゲートと撮影の待ちが長かった） |

次の Bolt 84（AC2・AC1）に残した点: 再設計を始めたときに割り当てた経路を見積りから外すこと、荷主への案内、新しい版の確定で旧版を `SUPERSEDED` にすること（Bolt 85）。再設計を始めた案件の「引き継ぎ元の予約の番号」は、予約を維持する扱いを Bolt 84 の計画で決める。

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-03 | 初版（draft。検証の結果を反映） | anthropic/claude-sonnet-5-5 |
| 2026-12-03 | 人の承認（CP-83-1〜5 は推奨のまま）を記録した | anthropic/claude-sonnet-5-5 |
| 2026-12-03 | 実装の結果と品質ゲートの成功を記録した（報告の承認待ち） | anthropic/claude-sonnet-5-5 |
