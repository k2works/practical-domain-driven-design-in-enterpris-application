-- 同じ情報源の続いている停止は 1 件まで（Bolt 77、CP-77-1）。集約の規則（開始の前の確認）に加えて、DB でも守る。部分索引（WHERE）は
-- PostgreSQL のベンダーの移行に置く（H2 の dev は集約の規則で足りる。ADR-007）。表は同じ版の移行で作ったばかりで、既存の行はない。
CREATE UNIQUE INDEX ux_outage_open_data_source
    ON external_data.outage (data_source_id)
 WHERE ended_at IS NULL;

COMMENT ON INDEX external_data.ux_outage_open_data_source IS '同じ情報源の続いている停止は 1 件だけ';
