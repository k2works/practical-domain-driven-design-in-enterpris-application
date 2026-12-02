---
type: Plan
title: "Bolt 81 計画 - 承認待ちの申請を予約ごとに 1 件に DB で縛る"
description: "W12 の Bolt 81（技術、SP 0。W11 週全体レビューの M-15）の計画。承認待ちの変更・取消申請を DB の部分一意索引で予約につき 1 件に縛る。スキーマの変更、既存データの確認、テストの、承認が要る判断を含む。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-02T08:52:57Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-02T08:52:57Z }
---

# Bolt 81 計画 - 承認待ちの申請を予約ごとに 1 件に DB で縛る

[W12 計画](iteration_plan-W12.md)の Bolt 81（技術、SP 0）。承認待ちの変更・取消申請は予約につき 1 件まで（B-INV-13）という規則を、今は予約の行のロックと予約の版だけで守っています。W11 の週全体レビューで architect が「DB の制約で縛っていない」と指摘しました（M-15。[w11_review_20261130](../../review/cargo-tracker/w11_review_20261130.md)）。同じ学びで Bolt 73 は、訂正の承認待ちに部分一意索引を足しています。申請にも同じ索引を足し、集約の規則が破れても承認待ちが 2 件にならないようにします。

**状態**: **承認済み（2026-12-02、human:kakimomokuri。「推奨のまま承認してコミット」）。** CP-81-1〜CP-81-3 は推奨のとおりです。実装は未着手です。

## 調べて分かったこと

| # | 事実 | 影響 |
| :--- | :--- | :--- |
| F-1 | `booking.amendment_request` に `status`（`PENDING`・`APPROVED`・`REJECTED`・`ESCALATED`）と `booking_id` がある。一意制約は `(booking_id, request_no)` だけで、承認待ちの件数を縛るものはない（`V20261128120000`、`V20261130100000`） | 索引は `booking_id` に `WHERE status = 'PENDING'` を付けて作る |
| F-2 | 集荷の後の申請は引き継いで `ESCALATED` にし、承認待ちにしない（B-INV-13、Bolt 66）。何度でも受け付ける | `ESCALATED` は索引の対象に入れない。`PENDING` だけを縛る |
| F-3 | Bolt 73 の `tracking.correction` が前例。部分索引（`WHERE`）は H2 で使えないので、PostgreSQL のベンダーの移行（`db/migration/postgresql`）に置き、H2 の dev は集約の規則と版で足りるとした（`V20261201100100`、ADR-007） | 同じ置き方にする |
| F-4 | 既存の `quotation` の索引（`V20261005170100` ほか）も部分索引を PostgreSQL のベンダーの移行に置いている | 置き場所の判断は 2 つの前例と一致する |
| F-5 | 申請の保存は予約の行を押さえて件数を数え、予約の版を進める。同じ予約への同時の申請は版の競合で断られる（`AmendmentRequestPersistenceIntegrationTest`） | 今の振る舞いでは索引に当たらない。索引は多重の防御で、画面や API の振る舞いは変えない |
| F-6 | 索引の作成は、承認待ちが 1 つの予約に 2 件以上あると失敗する。PostgreSQL の Flyway は移行を 1 つのトランザクションで実行するので、失敗すると移行は戻り、アプリは起動しない | 配備前に重複がないことを確かめる手順が要る（CP-81-2） |

## 確認ポイント（承認が要る判断）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-81-1 | 【スキーマの変更】索引の形と置き場所 | `PostgreSQL` のベンダーの移行に `CREATE UNIQUE INDEX ux_amendment_request_pending ON booking.amendment_request (booking_id) WHERE status = 'PENDING'` を足す（`COMMENT ON INDEX` 付き）。既存の移行は変えない。H2 には足さない（Bolt 73 と同じ） | 共通の移行に制約として足す: H2 が部分索引を使えず、開発環境が起動しない。ほかの状態も縛る: 引き継ぎ済みを何度も受け付ける規則（B-INV-13）に反する |
| CP-81-2 | 【既存データ】重複の確認 | **配備の前に重複がないことを確かめる**。確認の SQL（`SELECT booking_id, count(*) FROM booking.amendment_request WHERE status = 'PENDING' GROUP BY booking_id HAVING count(*) > 1`）を計画の結果と運用手順書の関連の節に載せる。ステージング・本番の確認は人が運用手順書のタスクで行う（独自のスクリプトは作らない）。重複があれば、移行は失敗して戻る（F-6）ので、データを自動では直さない | 移行の中で重複を直す: 業務のデータを黙って変えることになるので、しない。確認の手順なしで配備する: 失敗が配備の時に初めて分かる |
| CP-81-3 | 【振る舞い】索引に当たったときの扱い | **アプリの振る舞いは変えない。** 索引は集約の規則が破れたときの最後の防御で、当たれば既存の例外処理（データ整合性違反）に任せる。画面の文言・マニュアルの操作手順は変わらない | 索引に当たったら競合として扱う変換を足す: F-5 の通り通常は起きないので、起きない経路のための分岐を足さない |

`apps/cargo-tracker/**` と `docs/design/cargo-tracker/**` を push すると、デモ環境に配備されます。デモの DB は H2 で、この移行は PostgreSQL にだけ効きます。**push は、人が明示的に指示したときだけ行います。**

## 計画（承認の後に実行）

- [ ] (1) PostgreSQL の結合テストを先に書いて失敗を確かめる。承認待ちの申請を同じ予約に直接 2 件入れると断られる、別の予約・判断済み（承認・却下）・引き継ぎ済みは同じ予約にいくつあっても入る、承認待ちが判断された後は次の承認待ちが入る
- [ ] (2) PostgreSQL のベンダーの移行（`V20261202100000__add_amendment_request_pending_index.sql`）を足して、テストを通す
- [ ] (3) 重複の確認の SQL を、`PostgreSQL` に重複を入れたデータで動かして確かめる（件数が出ること、索引を足す前の状態でだけ出ること）
- [ ] (4) 設計文書（`data_model.md` に索引、`domain_model.md` の B-INV-13 に DB でも守ること、`test_strategy.md`）、ADR-007 の関連の節の更新要否の確認
- [ ] (5) 全部の品質ゲート（`spotlessApply check documentationTest uiTest`）を流し、この計画に結果と、重複の確認の手順を書く

見積りは 90 分です。画面の変更はないので、マニュアルとキャプチャは直しません（振る舞いが変わらないため）。

## 完了条件（DoD）

- [ ] 承認待ちの申請を、同じ予約に 2 件入れられないことを PostgreSQL のテストで確かめた
- [ ] 判断済み・引き継ぎ済みの申請は、同じ予約にいくつあっても入ることを確かめた
- [ ] 既存の移行を変えていない。H2 の dev は今までどおり起動する
- [ ] 配備前の重複の確認の手順を書いた
- [ ] `check`・`documentationTest`・`uiTest` が成功する
- [ ] マニュアルは、振る舞いが変わらないので直さない（理由を結果に書く）

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-02 | 初版（draft） | anthropic/claude-sonnet-5-5 |
