-- 本予約前の取下げ（Bolt 63、US-05 AC2、CP-63-1）。状態は今の WITHDRAWN（辞退で終了と同じ値）を使い、取下げの理由・操作者・時刻を持つ。
-- 3 つはそろって NULL かそろって値を持ち、値を持つのは WITHDRAWN のときだけ。値があれば取下げ、なければ見積りの辞退で終了（US-24）。
-- 列を足すだけで、前の版のアプリケーションは列を読まずに動く（取下げの行は新しい版が動いた後にできる）。
ALTER TABLE quotation.transport_request ADD COLUMN withdrawal_reason VARCHAR(4000);
ALTER TABLE quotation.transport_request ADD COLUMN withdrawn_by UUID;
ALTER TABLE quotation.transport_request ADD COLUMN withdrawn_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE quotation.transport_request ADD CONSTRAINT ck_transport_request_withdrawal
    CHECK ((withdrawal_reason IS NULL AND withdrawn_by IS NULL AND withdrawn_at IS NULL)
        OR (withdrawal_reason IS NOT NULL AND withdrawn_by IS NOT NULL AND withdrawn_at IS NOT NULL
            AND status = 'WITHDRAWN'));

COMMENT ON COLUMN quotation.transport_request.withdrawal_reason IS '取下げの理由（荷主が取り下げたとき）';
COMMENT ON COLUMN quotation.transport_request.withdrawn_by IS '取り下げた荷主担当者';
COMMENT ON COLUMN quotation.transport_request.withdrawn_at IS '取下げの時刻';
