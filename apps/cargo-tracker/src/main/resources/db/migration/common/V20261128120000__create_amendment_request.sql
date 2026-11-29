-- 本予約の後の変更・取消しの申請（Bolt 64、US-05 AC3、CP-64-1）。申請の間も予約の状態は変えず、状態は申請が持つ（B-INV-06）。
-- 判断の列は承認と却下（Bolt 65）、有人案件の受付番号は集荷の後の引き継ぎ（Bolt 66）で書く。承認待ちは予約につき 1 件まで（B-INV-13）で、
-- 予約の行のロックと予約の版で守る。表を足すだけで、前の版のアプリケーションは読み書きせずに動く。
CREATE TABLE booking.amendment_request (
    id                  UUID                     NOT NULL,
    booking_id          UUID                     NOT NULL,
    request_no          INTEGER                  NOT NULL,
    kind                VARCHAR(30)              NOT NULL,
    status              VARCHAR(30)              NOT NULL,
    requested_by        UUID                     NOT NULL,
    requested_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    reason              VARCHAR(4000)            NOT NULL,
    decided_by          UUID,
    decided_at          TIMESTAMP WITH TIME ZONE,
    decision_note       VARCHAR(4000),
    service_case_number VARCHAR(20),
    CONSTRAINT pk_amendment_request PRIMARY KEY (id),
    CONSTRAINT fk_amendment_request_booking FOREIGN KEY (booking_id) REFERENCES booking.booking (id),
    CONSTRAINT uk_amendment_request_no UNIQUE (booking_id, request_no),
    CONSTRAINT ck_amendment_request_no CHECK (request_no >= 1),
    CONSTRAINT ck_amendment_request_kind CHECK (kind IN ('CHANGE', 'CANCELLATION')),
    CONSTRAINT ck_amendment_request_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_amendment_request_decision CHECK (
        (status = 'PENDING' AND decided_by IS NULL AND decided_at IS NULL AND decision_note IS NULL)
        OR (status <> 'PENDING' AND decided_by IS NOT NULL AND decided_at IS NOT NULL))
);

COMMENT ON TABLE booking.amendment_request IS '変更取消申請';
COMMENT ON COLUMN booking.amendment_request.id IS '申請の ID';
COMMENT ON COLUMN booking.amendment_request.booking_id IS '予約 ID';
COMMENT ON COLUMN booking.amendment_request.request_no IS '申請番号（予約の中の連番）';
COMMENT ON COLUMN booking.amendment_request.kind IS '種類（変更・取消し）';
COMMENT ON COLUMN booking.amendment_request.status IS '状態';
COMMENT ON COLUMN booking.amendment_request.requested_by IS '申請した荷主担当者';
COMMENT ON COLUMN booking.amendment_request.requested_at IS '申請の時刻';
COMMENT ON COLUMN booking.amendment_request.reason IS '申請の内容と理由';
COMMENT ON COLUMN booking.amendment_request.decided_by IS '判断した営業担当者';
COMMENT ON COLUMN booking.amendment_request.decided_at IS '判断の時刻';
COMMENT ON COLUMN booking.amendment_request.decision_note IS '判断の理由';
COMMENT ON COLUMN booking.amendment_request.service_case_number IS '引き継いだ有人案件の受付番号';

-- #29 の返済（W11 の CP-6）。用語は「貨物種別」
COMMENT ON COLUMN booking.booking_version.cargo_category IS '貨物種別（見積りの写し）';
