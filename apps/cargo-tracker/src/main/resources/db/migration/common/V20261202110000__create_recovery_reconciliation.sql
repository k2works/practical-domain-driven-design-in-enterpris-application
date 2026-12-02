-- 復旧照合（Bolt 78、US-15 AC3、BR-12、CP-78-1）。データモデルの recovery_reconciliation と reconciliation_discrepancy を作る。
-- 停止期間ごとに復旧照合は 1 つ（outage_id の一意制約）。照合中は同じ停止期間で作り直す（差異ごと消して書き直す）ので、追記専用にはしない。
-- 完了（COMPLETED）は確認した人（confirmed_by）と完了の時刻（completed_at）が揃うときだけ（Bolt 79 が使う。この Bolt は照合中だけを書く）。
-- 差異の対応（resolution・resolved_by・resolved_at）も Bolt 79 が使うため、ここでは空のまま置く。
-- 表を足すだけで、前の版は読み書きせずに動く。
CREATE TABLE external_data.recovery_reconciliation (
    id                    UUID                     NOT NULL,
    outage_id             UUID                     NOT NULL,
    status                VARCHAR(20)              NOT NULL,
    expected_count        INTEGER                  NOT NULL,
    received_count        INTEGER                  NOT NULL,
    adopted_count         INTEGER                  NOT NULL,
    duplicate_count       INTEGER                  NOT NULL,
    quarantined_count     INTEGER                  NOT NULL,
    discrepancy_count     INTEGER                  NOT NULL,
    unattributable_count  INTEGER                  NOT NULL,
    started_by            UUID                     NOT NULL,
    started_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    confirmed_by          UUID,
    completed_at          TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_recovery_reconciliation PRIMARY KEY (id),
    CONSTRAINT uk_recovery_reconciliation_outage UNIQUE (outage_id),
    CONSTRAINT fk_recovery_reconciliation_outage FOREIGN KEY (outage_id) REFERENCES external_data.outage (id),
    CONSTRAINT ck_recovery_reconciliation_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT ck_recovery_reconciliation_counts CHECK (
        expected_count >= 0 AND received_count >= 0 AND adopted_count >= 0 AND duplicate_count >= 0
        AND quarantined_count >= 0 AND discrepancy_count >= 0 AND unattributable_count >= 0),
    CONSTRAINT ck_recovery_reconciliation_completed CHECK (
        (status = 'COMPLETED') = (completed_at IS NOT NULL AND confirmed_by IS NOT NULL))
);

COMMENT ON TABLE external_data.recovery_reconciliation IS '復旧照合';
COMMENT ON COLUMN external_data.recovery_reconciliation.id IS '復旧照合 ID';
COMMENT ON COLUMN external_data.recovery_reconciliation.outage_id IS '停止期間 ID（停止期間ごとに 1 つ）';
COMMENT ON COLUMN external_data.recovery_reconciliation.status IS '状態（IN_PROGRESS・COMPLETED）';
COMMENT ON COLUMN external_data.recovery_reconciliation.expected_count IS '期待する件数（データ責任者が提供元の知らせを見て入力）';
COMMENT ON COLUMN external_data.recovery_reconciliation.received_count IS '受信件数（停止期間の原本の物理行の合計）';
COMMENT ON COLUMN external_data.recovery_reconciliation.adopted_count IS '採用の受信記録の数';
COMMENT ON COLUMN external_data.recovery_reconciliation.duplicate_count IS '重複の受信記録の数';
COMMENT ON COLUMN external_data.recovery_reconciliation.quarantined_count IS '隔離の受信記録の数';
COMMENT ON COLUMN external_data.recovery_reconciliation.discrepancy_count IS '差異の受信記録の数';
COMMENT ON COLUMN external_data.recovery_reconciliation.unattributable_count IS '取得時刻がなく停止期間に結びつけられない受信記録の数';
COMMENT ON COLUMN external_data.recovery_reconciliation.started_by IS '照合を始めたデータ責任者';
COMMENT ON COLUMN external_data.recovery_reconciliation.started_at IS '照合を始めた時刻';
COMMENT ON COLUMN external_data.recovery_reconciliation.confirmed_by IS '完了を確認したデータ責任者（完了まで空。Bolt 79）';
COMMENT ON COLUMN external_data.recovery_reconciliation.completed_at IS '完了の時刻（完了まで空。Bolt 79）';

CREATE TABLE external_data.reconciliation_discrepancy (
    reconciliation_id  UUID           NOT NULL,
    discrepancy_no     INTEGER        NOT NULL,
    manual_entry_id    UUID           NOT NULL,
    received_record_id UUID,
    kind               VARCHAR(20)    NOT NULL,
    description        VARCHAR(4000)  NOT NULL,
    resolution         VARCHAR(4000),
    resolved_by        UUID,
    resolved_at        TIMESTAMP WITH TIME ZONE,
    CONSTRAINT pk_reconciliation_discrepancy PRIMARY KEY (reconciliation_id, discrepancy_no),
    CONSTRAINT fk_reconciliation_discrepancy_reconciliation FOREIGN KEY (reconciliation_id)
        REFERENCES external_data.recovery_reconciliation (id),
    CONSTRAINT fk_reconciliation_discrepancy_manual_entry FOREIGN KEY (manual_entry_id)
        REFERENCES external_data.manual_entry (id),
    CONSTRAINT fk_reconciliation_discrepancy_received_record FOREIGN KEY (received_record_id)
        REFERENCES external_data.received_record (id),
    CONSTRAINT ck_reconciliation_discrepancy_no CHECK (discrepancy_no >= 1),
    CONSTRAINT ck_reconciliation_discrepancy_kind CHECK (kind IN ('NO_ORIGINAL', 'VALUE_DIFFERS')),
    CONSTRAINT ck_reconciliation_discrepancy_original CHECK ((kind = 'NO_ORIGINAL') = (received_record_id IS NULL))
);

COMMENT ON TABLE external_data.reconciliation_discrepancy IS '手動情報との差異';
COMMENT ON COLUMN external_data.reconciliation_discrepancy.reconciliation_id IS '復旧照合 ID';
COMMENT ON COLUMN external_data.reconciliation_discrepancy.discrepancy_no IS '差異の番号（照合の中で 1 から）';
COMMENT ON COLUMN external_data.reconciliation_discrepancy.manual_entry_id IS '差異のある手動情報 ID';
COMMENT ON COLUMN external_data.reconciliation_discrepancy.received_record_id IS '比べた原本（受信記録）ID（原本なしのときは空）';
COMMENT ON COLUMN external_data.reconciliation_discrepancy.kind IS '差異の種類（NO_ORIGINAL・VALUE_DIFFERS）';
COMMENT ON COLUMN external_data.reconciliation_discrepancy.description IS '差異の説明';
COMMENT ON COLUMN external_data.reconciliation_discrepancy.resolution IS '対応の記録（未対応は空。Bolt 79）';
COMMENT ON COLUMN external_data.reconciliation_discrepancy.resolved_by IS '対応を記録したデータ責任者（Bolt 79）';
COMMENT ON COLUMN external_data.reconciliation_discrepancy.resolved_at IS '対応の時刻（Bolt 79）';
