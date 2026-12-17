-- 同じ実績の承認待ちの訂正は 1 件まで（Bolt 73、CP-73-1。W11 の M-15 の学び）。集約の規則と追跡記録の版で直列にしたうえで、
-- DB でも守る。部分索引（WHERE）は PostgreSQL のベンダーの移行に置く（H2 の dev は集約の規則と版で足りる。ADR-007）。
-- 表は同じ版の移行で作ったばかりで、既存の行はない。
CREATE UNIQUE INDEX ux_correction_pending_milestone
    ON tracking.correction (tracking_number, target_milestone_no)
 WHERE status = 'PENDING_APPROVAL';

COMMENT ON INDEX tracking.ux_correction_pending_milestone IS '同じ実績の承認待ちの訂正は 1 件だけ';
