-- 負荷テストの測定用データ（SCL-04: 7 年分で予約 約 2.5 万件、主要実績 約 50 万件）を、使い捨ての PostgreSQL に直接入れる。
--
-- 使い方（dev プロファイルのアプリを起動して Flyway が終わった後。測定用の使い捨ての DB だけ。ステージング・本番には使わない）:
--   docker exec -i <postgres のコンテナ> psql -U <所有者> -d <DB> -v ON_ERROR_STOP=1 < ops/loadtest/seed_scl04.sql
-- アプリを通さないので、監査記録・イベント・通知の送信は作らない。画面の照会と一覧の性能を測るためのデータで、業務の整合
-- （見積り・経路・予約の関連）は作らない。開発データ（企業 0001・0002、利用者 0101・0102）の荷主に件数を寄せる。
--
-- 内訳（件数は 2.5 万件の運送依頼・追跡記録、50 万件の主要実績）:
--   運送依頼 25,000 件（企業 0001 に 40%、企業 0002 に 60%。依頼番号は TR-2019〜2025）
--   追跡記録 25,000 件（同じ割合）、主要実績 500,000 件（1 件の追跡記録に 20 件）
--   通知 5,000 件（利用者 0101 宛）、照会記録 3,000 件（企業 0001）
-- 再実行すると主キー・一意制約で失敗する（二重に入れない）。

BEGIN;

-- 運送依頼
INSERT INTO quotation.transport_request (id, shipper_company_id, status, current_version_no, version, request_number)
SELECT ('00000000-0000-0000-1000-' || lpad(i::text, 12, '0'))::uuid,
       CASE WHEN i % 5 < 2 THEN '00000000-0000-0000-0000-000000000001'::uuid ELSE '00000000-0000-0000-0000-000000000002'::uuid END,
       (ARRAY['UNDER_REVIEW', 'QUOTING', 'QUOTED', 'ROUTING', 'AWAITING_APPROVAL', 'READY_TO_BOOK', 'BOOKED'])[1 + i % 7],
       1,
       0,
       'TR-' || (2019 + i % 7) || '-' || lpad((i / 7 + 1000)::text, 4, '0')
FROM generate_series(1, 25000) AS i;

INSERT INTO quotation.transport_request_version (transport_request_id, version_no, origin_unlocode, destination_unlocode, submitted_by,
                                                 submitted_at, consignee_company_id, arrival_deadline, cargo_category, package_type,
                                                 package_count, gross_weight_kg, volume_m3)
SELECT r.id,
       1,
       'JPTYO',
       'NLRTM',
       CASE WHEN r.shipper_company_id = '00000000-0000-0000-0000-000000000001'::uuid
            THEN '00000000-0000-0000-0000-000000000101'::uuid ELSE '00000000-0000-0000-0000-000000000102'::uuid END,
       now() - (((2500 * (25000 - i)) / 25000 + 3)::int * interval '1 day'),
       '00000000-0000-0000-0000-000000000201'::uuid,
       now() - (((2500 * (25000 - i)) / 25000)::int * interval '1 day') + interval '30 days',
       'GENERAL',
       'PALLET',
       12,
       8400.000,
       32.500
FROM (SELECT t.*, row_number() OVER (ORDER BY t.id) AS i FROM quotation.transport_request t
      WHERE t.id >= '00000000-0000-0000-1000-000000000001'::uuid AND t.id <= '00000000-0000-0000-1000-000000025000'::uuid) AS r;

-- 追跡記録（追跡番号は CT + 12 文字。許される字種 [A-HJKMNP-Z2-9] に収めるため、連番を 8 進数にして各桁を 2〜9 に当てる）
INSERT INTO tracking.tracking_record (tracking_number, booking_id, shipper_company_id, consignee_company_id, booking_status,
                                      routing_case_number, route_version_no, current_status, status_basis_milestone_no,
                                      original_eta, latest_eta, last_acquired_at, version, created_at, updated_at, latest_eta_basis)
SELECT 'CT' || (SELECT string_agg(substr('23456789', ((i >> (3 * k)) & 7) + 1, 1), '' ORDER BY k DESC) FROM generate_series(0, 11) AS k),
       ('00000000-0000-0000-2000-' || lpad(i::text, 12, '0'))::uuid,
       CASE WHEN i % 5 < 2 THEN '00000000-0000-0000-0000-000000000001'::uuid ELSE '00000000-0000-0000-0000-000000000002'::uuid END,
       '00000000-0000-0000-0000-000000000201'::uuid,
       'CONFIRMED',
       'RC-2026-' || lpad((i % 9000 + 1000)::text, 4, '0'),
       1,
       'IN_TRANSIT',
       6,
       now() - (((2500 * (25000 - i)) / 25000)::int * interval '1 day') + interval '6 days',
       now() - (((2500 * (25000 - i)) / 25000)::int * interval '1 day') + interval '6 days',
       now() - (((2500 * (25000 - i)) / 25000)::int * interval '1 day'),
       0,
       now() - (((2500 * (25000 - i)) / 25000 + 2)::int * interval '1 day'),
       now() - (((2500 * (25000 - i)) / 25000)::int * interval '1 day'),
       'ORIGINAL_ETA'
FROM generate_series(1, 25000) AS i;

-- 主要実績（1 件の追跡記録に 20 件。種類は 6 種を巡回する）
INSERT INTO tracking.milestone (tracking_number, milestone_no, kind, location_unlocode, occurred_at, source_kind, source_ref,
                                acquired_at, state, registered_by, registered_at)
SELECT t.tracking_number,
       m,
       (ARRAY['PICKUP', 'RECEIPT_AT_ORIGIN', 'DEPARTURE', 'TRANSSHIPMENT', 'ARRIVAL', 'DELIVERY'])[1 + (m - 1) % 6],
       CASE WHEN m % 2 = 0 THEN 'JPTYO' ELSE 'NLRTM' END,
       t.created_at + (m * interval '1 hour'),
       'FIELD_RECORD',
       'SEED-' || t.tracking_number || '-' || m,
       t.created_at + (m * interval '1 hour'),
       'ADOPTED',
       '00000000-0000-0000-0000-000000000303'::uuid,
       t.created_at + (m * interval '1 hour')
FROM tracking.tracking_record t
CROSS JOIN generate_series(1, 20) AS m
WHERE t.booking_id >= '00000000-0000-0000-2000-000000000001'::uuid AND t.booking_id <= '00000000-0000-0000-2000-000000025000'::uuid;

-- 予定区間（1 件の追跡記録に 2 区間。追跡の詳細の画面が読む。最後の区間の到着 = 作成の 8 日後 = 当初の到着予定）
INSERT INTO tracking.scheduled_leg (tracking_number, leg_no, voyage_number, load_unlocode, discharge_unlocode, departure_at, arrival_at)
SELECT t.tracking_number,
       leg,
       'V' || lpad((t.n % 500 + 1)::text, 3, '0'),
       CASE WHEN leg = 1 THEN 'JPTYO' ELSE 'SGSIN' END,
       CASE WHEN leg = 1 THEN 'SGSIN' ELSE 'NLRTM' END,
       t.created_at + make_interval(days => 3 * leg),
       t.created_at + make_interval(days => 3 * leg + 2)
FROM (SELECT tracking_number, created_at, row_number() OVER (ORDER BY tracking_number) AS n FROM tracking.tracking_record) AS t
CROSS JOIN generate_series(1, 2) AS leg;

-- 通知（利用者 0101 宛）
INSERT INTO notification.notification (id, event_id, recipient_user_id, email, kind, target_ref, locale, status, sent_at, created_at)
SELECT gen_random_uuid(),
       gen_random_uuid(),
       '00000000-0000-0000-0000-000000000101'::uuid,
       'shipper@dev.cargo-tracker.example',
       (ARRAY['QUOTATION_PRESENTED', 'ROUTE_APPROVED', 'QUOTATION_EXPIRING', 'BOOKING_CONFIRMED', 'TRACKING_UNDER_REVIEW'])[1 + i % 5],
       'TR-' || (2019 + i % 7) || '-' || lpad((i / 7 + 1000)::text, 4, '0'),
       'ja',
       'SENT',
       now() - (i * interval '1 hour'),
       now() - (i * interval '1 hour')
FROM generate_series(1, 5000) AS i;

-- 照会記録（企業 0001 の荷主が追跡の画面から照会した記録）
INSERT INTO tracking.inquiry_record (id, channel, shipper_company_id, tracking_number, inquirer_kind, inquirer_user_id, received_at,
                                     escalated, created_at)
SELECT gen_random_uuid(),
       'WEB_SELF',
       '00000000-0000-0000-0000-000000000001'::uuid,
       t.tracking_number,
       'SHIPPER',
       '00000000-0000-0000-0000-000000000101'::uuid,
       now() - (t.n::int * interval '1 hour'),
       false,
       now() - (t.n::int * interval '1 hour')
FROM (SELECT tracking_number, row_number() OVER (ORDER BY tracking_number) AS n
      FROM tracking.tracking_record WHERE shipper_company_id = '00000000-0000-0000-0000-000000000001'::uuid
        AND booking_id >= '00000000-0000-0000-2000-000000000001'::uuid LIMIT 3000) AS t;

COMMIT;

ANALYZE;
