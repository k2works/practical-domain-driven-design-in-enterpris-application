-- 参照許可（US-19、BR-07、IA-INV-05・06。W14 の Bolt 90、データモデル「アクセス・監査」）。荷主担当者が予約単位で荷受人企業に与える照会の許可。
-- Bolt 90 は招待（INVITED）までを作る。受諾（ACTIVE。consignee_user_id・accepted_at が入る）は Bolt 91、取消し（REVOKED）は Bolt 92。
-- 予約は別のコンテキストなので、booking_id に外部キーは張らない（予約の公開 API が引いた ID を持つ）。
-- 取り消した許可・期限を過ぎた招待も履歴として残すので、削除しない（削除禁止の印 [no-delete]）。
-- 同じ予約・荷受人企業に開いた許可（INVITED・ACTIVE）を重複させないことは、アプリケーションで確かめ、PostgreSQL では部分一意索引でも守る
-- （部分索引は PostgreSQL の移行に置く。ADR-007）。
CREATE TABLE identity.access_grant (
    id                   UUID                     NOT NULL,
    booking_id           UUID                     NOT NULL,
    consignee_company_id UUID                     NOT NULL,
    consignee_user_id    UUID,
    status               VARCHAR(30)              NOT NULL,
    valid_until          TIMESTAMP WITH TIME ZONE NOT NULL,
    invited_by           UUID                     NOT NULL,
    invited_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    accepted_at          TIMESTAMP WITH TIME ZONE,
    revoked_by           UUID,
    revoked_at           TIMESTAMP WITH TIME ZONE,
    version              BIGINT                   NOT NULL,
    CONSTRAINT pk_access_grant PRIMARY KEY (id),
    CONSTRAINT fk_access_grant_consignee_company FOREIGN KEY (consignee_company_id) REFERENCES identity.company (id),
    CONSTRAINT fk_access_grant_consignee_user FOREIGN KEY (consignee_user_id) REFERENCES identity.app_user (id),
    CONSTRAINT ck_access_grant_status CHECK (status IN ('INVITED', 'ACTIVE', 'REVOKED', 'EXPIRED')),
    CONSTRAINT ck_access_grant_valid_until CHECK (valid_until > invited_at)
);

-- 予約の許可の照会（重複の確認、荷受人の参照の確かめ）に使う
CREATE INDEX ix_access_grant_booking_company ON identity.access_grant (booking_id, consignee_company_id);

COMMENT ON TABLE identity.access_grant IS '参照許可 [no-delete]';
COMMENT ON COLUMN identity.access_grant.id IS '参照許可 ID';
COMMENT ON COLUMN identity.access_grant.booking_id IS '予約 ID（予約の公開 API が引いた値。外部キーは張らない）';
COMMENT ON COLUMN identity.access_grant.consignee_company_id IS '荷受人企業 ID（予約の荷受人と一致する企業）';
COMMENT ON COLUMN identity.access_grant.consignee_user_id IS '受諾した荷受人の利用者 ID（受諾まではなし）';
COMMENT ON COLUMN identity.access_grant.status IS '状態（INVITED: 招待中、ACTIVE: 受諾済み、REVOKED: 取消し、EXPIRED: 期限切れ）';
COMMENT ON COLUMN identity.access_grant.valid_until IS '有効期限（招待の日から 14 日）';
COMMENT ON COLUMN identity.access_grant.invited_by IS '招待した荷主担当者の利用者 ID';
COMMENT ON COLUMN identity.access_grant.invited_at IS '招待の時刻';
COMMENT ON COLUMN identity.access_grant.accepted_at IS '受諾の時刻';
COMMENT ON COLUMN identity.access_grant.revoked_by IS '取り消した荷主担当者の利用者 ID';
COMMENT ON COLUMN identity.access_grant.revoked_at IS '取消しの時刻';
COMMENT ON COLUMN identity.access_grant.version IS '楽観ロックの版';
