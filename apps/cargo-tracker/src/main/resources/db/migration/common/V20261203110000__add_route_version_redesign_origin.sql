-- US-08 AC3 の準備（Bolt 83）。再設計で作った経路版に、前の版の番号と、引き継いだ再設計条件（不適合の理由の区分と、参照した旧情報版）を持たせる。
-- 持つのは再設計で作った版だけ（2 列はそろって NULL かそろって値）。旧版の行は書き換えない。再設計条件は 1 つの文字列で、形は
-- 「理由の区分を空白で区切る;旧情報版を空白で区切る」（例 DEADLINE_EXCEEDED;V-201@1 V-301@1）。
ALTER TABLE routing.route_version ADD COLUMN previous_route_version_no INTEGER;
ALTER TABLE routing.route_version ADD COLUMN redesign_cause VARCHAR(4000);
ALTER TABLE routing.route_version ADD CONSTRAINT ck_route_version_origin CHECK (
    (previous_route_version_no IS NULL AND redesign_cause IS NULL)
    OR (previous_route_version_no IS NOT NULL AND redesign_cause IS NOT NULL
        AND previous_route_version_no >= 1 AND previous_route_version_no < route_version_no));
ALTER TABLE routing.route_version ADD CONSTRAINT fk_route_version_previous
    FOREIGN KEY (routing_case_id, previous_route_version_no)
    REFERENCES routing.route_version (routing_case_id, route_version_no);

COMMENT ON COLUMN routing.route_version.previous_route_version_no IS '前の経路版番号（再設計で作った版だけ。US-08）';
COMMENT ON COLUMN routing.route_version.redesign_cause IS '再設計条件（理由の区分を空白で区切る;旧情報版を空白で区切る。再設計で作った版だけ。US-08）';
