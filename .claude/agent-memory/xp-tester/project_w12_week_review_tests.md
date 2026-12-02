---
name: project-w12-week-review-tests
description: W12 週全体（Bolt 73〜79・60・81）のテストレビューで残った点（2026-12-02）
metadata:
  type: project
---

W12 週全体のテストレビュー（2026-12-02）で残した指摘。

- US-15 の並行: 復旧と手動情報の登録、照合の開始と差異の対応はどちらも停止の行の FOR UPDATE で直列にするが、PostgreSQL の並行テストがない。Bolt 77 の計画のステップ (3) は「終了と登録が重なる場合を含める」と書いたのに、該当するテストが見つからない
- OutageService の DuplicateOpenOutageException の catch は、findOpen が先に断るので単体テストでは届かない。NESTED のセーブポイントからの回復は検証されていない
- countWithoutAcquiredTimeSince の `ingested_at >= since` は、境界ちょうどの値を契約テストで固めていない（±1 秒だけ）。上限（復旧）もない
- Bolt 60 の S3: getObjectTagging の例外（S3Exception）は未処理で、一覧は書類ごとに S3 を呼ぶ。失敗時の振る舞いを決めたテストがない。実環境の GuardDuty は人が確かめる
- Bolt 81 の索引は、生の SQL で確かめただけ。リポジトリを通した違反の写し方と、種類（CHANGE と CANCELLATION）が混ざる場合は確かめていない
- 失敗を確かめていないテスト: Bolt 73・74・75 の認可と `@ui`、74 の承認の保存、76 の永続化、77・78 の `@ui` と認可

**Why:** 次の週のレビューや締めで、同じ箇所を見直すため。
**How to apply:** US-15 や書類の保存に触る Bolt では、上の抜けが埋まったかを先に確かめる。関連: [[project-w11-us05-amendment-tests]]
