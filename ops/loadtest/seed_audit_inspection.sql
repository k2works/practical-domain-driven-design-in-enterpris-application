-- 点検つきの S-21（監査記録の照会）を測るための、監査記録の追加（Bolt 110-2。J-8）。
--
-- seed_scl04.sql の後に流す。SCL-04 の追跡の実績（tracking.milestone。人の登録＝data_source_id が空のもの）に対応する監査記録
-- （MILESTONE_REGISTERED。対象は TRACKING_RECORD、対象の版は実績の番号）を、直近 90 日分入れる。100 件に 1 件は記録を入れず、
-- 点検が欠落として並べる件数も測りに含める（約 1 %）。
--
-- アプリの設定 cargotracker.audit.completeness-start を、この範囲より前（例 2026-11-01T00:00:00Z）にして起動する。
-- アプリを通さずに SQL で入れるので、業務のコマンドが書く記録とは経路が違う（列の値は同じ形）。
-- 流す: docker exec -i <postgres> psql -U postgres -d cargotracker < ops/loadtest/seed_audit_inspection.sql
INSERT INTO identity.audit_record (id, occurred_at, actor_user_id, actor_company_id, action, result, target_type, target_id, target_version,
                                   before_state, after_state)
SELECT gen_random_uuid(),
       m.registered_at + interval '1 second',
       '00000000-0000-0000-0000-000000000303'::uuid,
       t.shipper_company_id,
       'MILESTONE_REGISTERED',
       'SUCCESS',
       'TRACKING_RECORD',
       m.tracking_number,
       m.milestone_no::text,
       NULL,
       'REGISTERED'
FROM tracking.milestone m
JOIN tracking.tracking_record t ON t.tracking_number = m.tracking_number
WHERE m.data_source_id IS NULL
  AND m.registered_at >= now() - interval '90 days'
  AND m.registered_at < now()
  AND (m.milestone_no + abs(hashtext(m.tracking_number))) % 100 <> 0;
