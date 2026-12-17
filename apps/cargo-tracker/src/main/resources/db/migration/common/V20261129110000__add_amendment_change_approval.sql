-- 変更の申請の承認（Bolt 65-1、US-05 AC4、CP-65-2）。料金か経路に影響する変更は、版 1 を保持したまま、写しの予約版 2 を作って予約を
-- 変更中にする。版 2 は確定していないので、確定者と確定の時刻は空（2 つはそろって NULL かそろって値を持つ）。影響の 2 つは申請が持ち、
-- 承認した変更の申請のときだけ値を持つ。列の NOT NULL を外すのと列を足すだけで、前の版のアプリケーションが書く行は変わらない。ただし、
-- 前の版は確定していない予約版を読めないので、版 2 のできた後は前の版に戻さない。
ALTER TABLE booking.booking_version ALTER COLUMN confirmed_by DROP NOT NULL;
ALTER TABLE booking.booking_version ALTER COLUMN committed_at DROP NOT NULL;

ALTER TABLE booking.booking_version ADD CONSTRAINT ck_booking_version_confirmation
    CHECK ((confirmed_by IS NULL AND committed_at IS NULL)
        OR (confirmed_by IS NOT NULL AND committed_at IS NOT NULL));

ALTER TABLE booking.amendment_request ADD COLUMN price_affected BOOLEAN;
ALTER TABLE booking.amendment_request ADD COLUMN route_affected BOOLEAN;

ALTER TABLE booking.amendment_request ADD CONSTRAINT ck_amendment_request_impact CHECK (
    (price_affected IS NULL AND route_affected IS NULL AND NOT (kind = 'CHANGE' AND status = 'APPROVED'))
    OR (price_affected IS NOT NULL AND route_affected IS NOT NULL AND kind = 'CHANGE' AND status = 'APPROVED'));

COMMENT ON COLUMN booking.amendment_request.price_affected IS '料金に影響する（承認した変更の申請）';
COMMENT ON COLUMN booking.amendment_request.route_affected IS '経路に影響する（承認した変更の申請）';
