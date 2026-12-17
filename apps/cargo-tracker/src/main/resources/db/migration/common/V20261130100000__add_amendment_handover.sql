-- 集荷の後の変更・取消しの有人対応への引き継ぎ（Bolt 66、US-05 AC6、CP-66-3）。状態「有人対応へ引き継ぎ」（ESCALATED）を足す。引き継いだ
-- 申請は判断者と判断の理由を持たず、引き継いだ時刻（decided_at）と有人案件の受付番号（service_case_number）を持つ。ほかの状態は受付番号を
-- 持たない。受付番号の列は Bolt 64 の移行で作ってあり、これまで書いていないので、今ある行は新しい制約を満たす。制約を置き換えるだけだが、
-- 前の版のアプリケーションは新しい状態を読めないので、引き継いだ申請のできた後は前の版に戻さない。
ALTER TABLE booking.amendment_request DROP CONSTRAINT ck_amendment_request_status;
ALTER TABLE booking.amendment_request ADD CONSTRAINT ck_amendment_request_status
    CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'ESCALATED'));

ALTER TABLE booking.amendment_request DROP CONSTRAINT ck_amendment_request_decision;
ALTER TABLE booking.amendment_request ADD CONSTRAINT ck_amendment_request_decision CHECK (
    (status = 'PENDING' AND decided_by IS NULL AND decided_at IS NULL AND decision_note IS NULL
        AND service_case_number IS NULL)
    OR (status IN ('APPROVED', 'REJECTED') AND decided_by IS NOT NULL AND decided_at IS NOT NULL
        AND service_case_number IS NULL)
    OR (status = 'ESCALATED' AND decided_by IS NULL AND decided_at IS NOT NULL AND decision_note IS NULL
        AND service_case_number IS NOT NULL));

COMMENT ON COLUMN booking.amendment_request.decided_at IS '判断の時刻（引き継いだ申請は引き継ぎの時刻）';
