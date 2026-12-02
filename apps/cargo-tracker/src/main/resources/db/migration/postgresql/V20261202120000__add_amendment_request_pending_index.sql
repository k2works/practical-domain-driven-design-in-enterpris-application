-- 承認待ちの変更・取消申請は予約につき 1 件まで（B-INV-13。W11 の M-15、Bolt 81）。集約の規則（予約の行のロックと予約の版）で
-- 直列にしたうえで、DB でも守る。部分索引（WHERE）は PostgreSQL のベンダーの移行に置く（H2 の dev は集約の規則と版で足りる。
-- ADR-007。Bolt 73 の ux_correction_pending_milestone と同じ置き方）。引き継ぎ済み（ESCALATED）は承認待ちにしない（何度でも
-- 受け付ける）ので対象にしない。
-- 承認待ちが 1 つの予約に 2 件以上ある行があると、この索引は作れず移行は戻る（Flyway は PostgreSQL で 1 つのトランザクションで実行する）。
-- 配備の前に、次の SQL が 0 行であることを確かめる（業務のデータは移行で直さない）:
--   SELECT booking_id, count(*) FROM booking.amendment_request WHERE status = 'PENDING' GROUP BY booking_id HAVING count(*) > 1;
CREATE UNIQUE INDEX ux_amendment_request_pending
    ON booking.amendment_request (booking_id)
 WHERE status = 'PENDING';

COMMENT ON INDEX booking.ux_amendment_request_pending IS '予約につき承認待ちの申請は 1 件だけ';
