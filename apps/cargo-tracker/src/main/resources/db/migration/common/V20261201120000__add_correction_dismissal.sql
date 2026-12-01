-- 実績の訂正の却下（Bolt 74-1、CP-74-1-1）。却下した人・時刻・理由を持ち、状態ごとに持てる列を決める制約へ置き換える。
-- 承認待ちは承認の列も却下の列も空、反映済みは承認の列だけ、却下は却下の 3 列だけを持つ。今の行は承認待ちと反映済みだけで、どちらも満たす。
-- 列を足すだけで、前の版のアプリケーションは読み書きせずに動く（却下の行は前の版では読めない）。
ALTER TABLE tracking.correction ADD COLUMN rejected_by UUID;
ALTER TABLE tracking.correction ADD COLUMN rejected_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE tracking.correction ADD COLUMN rejection_reason VARCHAR(4000);

ALTER TABLE tracking.correction DROP CONSTRAINT ck_correction_approval;
ALTER TABLE tracking.correction ADD CONSTRAINT ck_correction_decision CHECK (
    (status = 'PENDING_APPROVAL'
        AND approved_by IS NULL AND approved_at IS NULL
        AND rejected_by IS NULL AND rejected_at IS NULL AND rejection_reason IS NULL)
    OR (status = 'APPLIED'
        AND approved_by IS NOT NULL AND approved_at IS NOT NULL
        AND rejected_by IS NULL AND rejected_at IS NULL AND rejection_reason IS NULL)
    OR (status = 'REJECTED'
        AND approved_by IS NULL AND approved_at IS NULL
        AND rejected_by IS NOT NULL AND rejected_at IS NOT NULL AND rejection_reason IS NOT NULL));

COMMENT ON COLUMN tracking.correction.rejected_by IS '却下した追跡管理者';
COMMENT ON COLUMN tracking.correction.rejected_at IS '却下の時刻';
COMMENT ON COLUMN tracking.correction.rejection_reason IS '却下の理由';
