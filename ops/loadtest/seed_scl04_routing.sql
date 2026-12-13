-- 負荷テストの測定用データ（経路設計案件の一覧 S-05 の量）。seed_scl04.sql の続きに、使い捨ての PostgreSQL へ直接入れる。
--
-- 使い方（seed_scl04.sql を入れた後。測定用の使い捨ての DB だけ。ステージング・本番には使わない）:
--   docker exec -i <postgres のコンテナ> psql -U <所有者> -d <DB> -v ON_ERROR_STOP=1 < ops/loadtest/seed_scl04_routing.sql
-- アプリを通さないので、監査記録・イベントは作らない。一覧の件数と並びを測るためのデータで、候補・区間は作らない。
--
-- 内訳: 経路設計案件 25,000 件（seed_scl04.sql の運送依頼 1 件に 1 件。荷主は同じ割合［企業 0001 に 40%、企業 0002 に 60%］）、
-- 経路版は各案件に 1 つ（DRAFT 40%、CANDIDATES_PRESENTED 40%、EXPERT_REVIEW 20%）。
-- 案件番号は RC-<年>-<4 桁>（年は 2019〜2025。dev の RC-2026-09xx と重ならない）。
-- 再実行すると主キー・一意制約で失敗する（二重に入れない）。

BEGIN;

INSERT INTO routing.routing_case (id, case_number, transport_request_id, transport_request_number, transport_request_version_no,
                                  quotation_id, route_policy_via, origin_unlocode, destination_unlocode, arrival_deadline,
                                  cargo_category, requested_at, version, created_at, updated_at, quotation_expires_at,
                                  shipper_company_id)
SELECT ('00000000-0000-0000-3000-' || lpad(i::text, 12, '0'))::uuid,
       'RC-' || (2019 + i % 7) || '-' || lpad((i / 7 + 1000)::text, 4, '0'),
       r.id,
       r.request_number,
       1,
       ('00000000-0000-0000-4000-' || lpad(i::text, 12, '0'))::uuid,
       NULL,
       'JPTYO',
       'NLRTM',
       now() + interval '30 days',
       'GENERAL',
       now() - (((2500 * (25000 - i)) / 25000)::int * interval '1 day'),
       0,
       now() - (((2500 * (25000 - i)) / 25000)::int * interval '1 day'),
       now() - (((2500 * (25000 - i)) / 25000)::int * interval '1 day'),
       now() + ((i % 60) * interval '1 day'),
       r.shipper_company_id
FROM (SELECT t.*, row_number() OVER (ORDER BY t.id) AS i FROM quotation.transport_request t
      WHERE t.id >= '00000000-0000-0000-1000-000000000001'::uuid AND t.id <= '00000000-0000-0000-1000-000000025000'::uuid) AS r;

INSERT INTO routing.route_version (routing_case_id, route_version_no, status, candidates_evaluated_at, created_at)
SELECT c.id,
       1,
       s.status,
       CASE WHEN s.status = 'DRAFT' THEN NULL ELSE c.requested_at + interval '1 hour' END,
       c.requested_at
FROM (SELECT rc.*, row_number() OVER (ORDER BY rc.id) AS i FROM routing.routing_case rc
      WHERE rc.id >= '00000000-0000-0000-3000-000000000001'::uuid AND rc.id <= '00000000-0000-0000-3000-000000025000'::uuid) AS c
     CROSS JOIN LATERAL (SELECT (ARRAY['DRAFT', 'DRAFT', 'CANDIDATES_PRESENTED', 'CANDIDATES_PRESENTED', 'EXPERT_REVIEW'])[1 + c.i % 5] AS status) AS s;

COMMIT;

ANALYZE routing.routing_case;
ANALYZE routing.route_version;
