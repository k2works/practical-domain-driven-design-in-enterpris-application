-- 連携停止の記録と手動情報（Bolt 77、US-15 AC1、BR-08、CP-77-1）。データモデルの outage と manual_entry を作る。データモデルから 2 点を改める:
-- (a) 停止期間に、開始を記録した人（started_by）と復旧を記録した人（ended_by）を足す（誰が記録したかを残す）。
-- (b) 手動情報の停止期間（outage_id）を必須にする（AC1 は停止中の登録で、停止期間のない手動情報は復旧の後の照合の対象から漏れる）。
-- 表を足すだけで、前の版は読み書きせずに動く。手動情報は追記専用（修正も削除もしない）で、印を付ける。
-- 同じ情報源の続いている停止は 1 件まで。部分一意索引（WHERE）は PostgreSQL のベンダーの移行に置く（H2 の dev は集約の規則で足りる。ADR-007）。
CREATE TABLE external_data.outage (
    id             UUID                     NOT NULL,
    data_source_id UUID                     NOT NULL,
    started_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    started_by     UUID                     NOT NULL,
    ended_at       TIMESTAMP WITH TIME ZONE,
    ended_by       UUID,
    CONSTRAINT pk_outage PRIMARY KEY (id),
    CONSTRAINT fk_outage_data_source FOREIGN KEY (data_source_id) REFERENCES external_data.data_source (id),
    CONSTRAINT ck_outage_ended_after_started CHECK (ended_at IS NULL OR ended_at > started_at),
    CONSTRAINT ck_outage_ended_together CHECK ((ended_at IS NULL) = (ended_by IS NULL))
);

COMMENT ON TABLE external_data.outage IS '停止期間';
COMMENT ON COLUMN external_data.outage.id IS '停止期間 ID';
COMMENT ON COLUMN external_data.outage.data_source_id IS '情報源 ID';
COMMENT ON COLUMN external_data.outage.started_at IS '開始の時刻';
COMMENT ON COLUMN external_data.outage.started_by IS '開始を記録したデータ責任者';
COMMENT ON COLUMN external_data.outage.ended_at IS '復旧の時刻（続いている間は空）';
COMMENT ON COLUMN external_data.outage.ended_by IS '復旧を記録したデータ責任者（続いている間は空）';

CREATE TABLE external_data.manual_entry (
    id             UUID                     NOT NULL,
    data_source_id UUID                     NOT NULL,
    outage_id      UUID                     NOT NULL,
    source_ref     VARCHAR(200)             NOT NULL,
    entered_by     UUID                     NOT NULL,
    entered_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    provisional    BOOLEAN                  NOT NULL,
    target_type    VARCHAR(30)              NOT NULL,
    target_key     VARCHAR(100)             NOT NULL,
    value_summary  VARCHAR(4000)            NOT NULL,
    CONSTRAINT pk_manual_entry PRIMARY KEY (id),
    CONSTRAINT fk_manual_entry_data_source FOREIGN KEY (data_source_id) REFERENCES external_data.data_source (id),
    CONSTRAINT fk_manual_entry_outage FOREIGN KEY (outage_id) REFERENCES external_data.outage (id),
    CONSTRAINT ck_manual_entry_target_type CHECK (target_type IN ('VOYAGE', 'MILESTONE'))
);

CREATE INDEX ix_manual_entry_outage ON external_data.manual_entry (outage_id, entered_at);

COMMENT ON TABLE external_data.manual_entry IS '手動情報 [append-only]';
COMMENT ON COLUMN external_data.manual_entry.id IS '手動情報 ID';
COMMENT ON COLUMN external_data.manual_entry.data_source_id IS '情報源 ID';
COMMENT ON COLUMN external_data.manual_entry.outage_id IS '停止期間 ID';
COMMENT ON COLUMN external_data.manual_entry.source_ref IS '出典の参照（例: 電話の相手と日時）';
COMMENT ON COLUMN external_data.manual_entry.entered_by IS '入力したデータ責任者';
COMMENT ON COLUMN external_data.manual_entry.entered_at IS '入力の時刻';
COMMENT ON COLUMN external_data.manual_entry.provisional IS '仮の状態';
COMMENT ON COLUMN external_data.manual_entry.target_type IS '対象の種類（VOYAGE・MILESTONE）';
COMMENT ON COLUMN external_data.manual_entry.target_key IS '対象のキー（航海番号か追跡番号）';
COMMENT ON COLUMN external_data.manual_entry.value_summary IS '内容の文';
