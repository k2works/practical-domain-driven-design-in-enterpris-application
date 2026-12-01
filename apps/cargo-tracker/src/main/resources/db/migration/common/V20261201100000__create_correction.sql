-- 主要実績の訂正（Bolt 73、US-13、CP-73-1）。原実績は削除も上書きもせず、理由を付けた新しい値を訂正として足す（T-INV-01・06、BR-05）。
-- 承認の列は承認（Bolt 74）で書く。承認者は登録者と違う。同じ実績の承認待ちは 1 件までで、集約の規則と版、PostgreSQL の部分一意索引
-- （ベンダーの移行）で守る。表を足すだけで、前の版のアプリケーションは読み書きせずに動く。
CREATE TABLE tracking.correction (
    id                    UUID                     NOT NULL,
    tracking_number       VARCHAR(20)              NOT NULL,
    correction_no         INTEGER                  NOT NULL,
    target_milestone_no   INTEGER                  NOT NULL,
    new_kind              VARCHAR(30)              NOT NULL,
    new_location_unlocode CHAR(5)                  NOT NULL,
    new_occurred_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    reason                VARCHAR(4000)            NOT NULL,
    status                VARCHAR(30)              NOT NULL,
    registered_by         UUID                     NOT NULL,
    registered_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    approved_by           UUID,
    approved_at           TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_correction PRIMARY KEY (id),
    CONSTRAINT fk_correction_milestone FOREIGN KEY (tracking_number, target_milestone_no)
        REFERENCES tracking.milestone (tracking_number, milestone_no),
    CONSTRAINT uk_correction_no UNIQUE (tracking_number, correction_no),
    CONSTRAINT ck_correction_no CHECK (correction_no >= 1),
    CONSTRAINT ck_correction_kind CHECK (new_kind IN (
        'PICKUP', 'RECEIPT_AT_ORIGIN', 'DEPARTURE', 'TRANSSHIPMENT', 'ARRIVAL', 'DELIVERY')),
    CONSTRAINT ck_correction_status CHECK (status IN ('PENDING_APPROVAL', 'APPLIED', 'REJECTED')),
    -- 承認者と承認の時刻はそろって空かそろって値で、承認待ちは持たない
    CONSTRAINT ck_correction_approval CHECK (
        (approved_by IS NULL AND approved_at IS NULL)
        OR (approved_by IS NOT NULL AND approved_at IS NOT NULL AND status <> 'PENDING_APPROVAL')),
    CONSTRAINT ck_correction_approver CHECK (approved_by IS NULL OR approved_by <> registered_by)
);

COMMENT ON TABLE tracking.correction IS '訂正';
COMMENT ON COLUMN tracking.correction.id IS '訂正の ID';
COMMENT ON COLUMN tracking.correction.tracking_number IS '追跡番号';
COMMENT ON COLUMN tracking.correction.correction_no IS '訂正番号（追跡記録の中の連番）';
COMMENT ON COLUMN tracking.correction.target_milestone_no IS '対象の実績番号';
COMMENT ON COLUMN tracking.correction.new_kind IS '訂正の種類';
COMMENT ON COLUMN tracking.correction.new_location_unlocode IS '訂正の場所';
COMMENT ON COLUMN tracking.correction.new_occurred_at IS '訂正の発生時刻';
COMMENT ON COLUMN tracking.correction.reason IS '訂正の理由';
COMMENT ON COLUMN tracking.correction.status IS '状態';
COMMENT ON COLUMN tracking.correction.registered_by IS '登録した追跡管理者';
COMMENT ON COLUMN tracking.correction.registered_at IS '登録の時刻';
COMMENT ON COLUMN tracking.correction.approved_by IS '承認した追跡管理者';
COMMENT ON COLUMN tracking.correction.approved_at IS '承認の時刻';
