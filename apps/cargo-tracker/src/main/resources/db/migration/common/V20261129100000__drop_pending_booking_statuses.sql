-- 使わない予約の状態「変更申請中」「取消申請中」を制約から消す（Bolt 65、CP-65-4）。申請の間も予約の状態は変えず、承認待ちは申請が持つ
-- （B-INV-06。Bolt 64）。2 つの値を書く経路はこれまでなかったので、行は変えない。前の版のアプリケーションもこの 2 つを書かない。
ALTER TABLE booking.booking DROP CONSTRAINT ck_booking_status;

ALTER TABLE booking.booking ADD CONSTRAINT ck_booking_status
    CHECK (status IN ('CONFIRMED', 'AMENDING', 'CANCELLED', 'IN_TRANSIT', 'COMPLETED'));
