-- 同じ予約・荷受人企業に、招待中か受諾済みの参照許可は 1 件まで（IA-INV-05。US-19 AC5。W14 の Bolt 90）。アプリケーションの確認を
-- すり抜ける並行した招待を DB でも弾く。部分索引（WHERE）は PostgreSQL のベンダーの移行に置く（H2 の dev はアプリケーションの確認で
-- 足りる。ADR-007。ux_amendment_request_pending と同じ置き方）。取消し・期限切れの許可は対象にしない（何度でも招待し直せる）。
-- 表は Bolt 90 で作ったので、既存の行に重複はない（配備の前の重複確認 SQL は要らない。確かめるなら次の SQL が 0 行）:
--   SELECT booking_id, consignee_company_id, count(*) FROM identity.access_grant
--    WHERE status IN ('INVITED', 'ACTIVE') GROUP BY booking_id, consignee_company_id HAVING count(*) > 1;
CREATE UNIQUE INDEX ux_access_grant_open
    ON identity.access_grant (booking_id, consignee_company_id)
 WHERE status IN ('INVITED', 'ACTIVE');

COMMENT ON INDEX identity.ux_access_grant_open IS '予約・荷受人企業につき開いた許可は 1 件だけ';
