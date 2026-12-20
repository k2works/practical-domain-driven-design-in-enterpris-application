-- 点検の根拠を約 10 倍（31 日で約 6 万件）にする（Bolt 115。non_functional の PERF-07、運用タスク手順書の「負荷テスト」）。
--
-- seed_scl04.sql の後、seed_audit_inspection.sql の前に流す。90 日より前の追跡の実績の一部の登録の時刻を、直近 29 日の中へ移す
-- （行は増やさない）。続けて seed_audit_inspection.sql を流すと、移した実績の監査記録も入る。
-- 測定用の使い捨ての DB だけで流す（ステージング・本番には使わない）:
--   docker exec -i <postgres> psql -U <所有者> -d <DB> -v ON_ERROR_STOP=1 < ops/loadtest/seed_audit_inspection_10x.sql
UPDATE tracking.milestone m
SET registered_at = now() - make_interval(days => abs(hashtext(m.tracking_number)) % 29, mins => m.milestone_no)
WHERE m.data_source_id IS NULL
  AND m.registered_at < now() - interval '90 days'
  AND abs(hashtext(m.tracking_number)) % 1000 < 112;

ANALYZE tracking.milestone;

SELECT count(*) AS evidence_in_30_days
FROM tracking.milestone
WHERE data_source_id IS NULL
  AND registered_at >= now() - interval '30 days'
  AND registered_at < now();
