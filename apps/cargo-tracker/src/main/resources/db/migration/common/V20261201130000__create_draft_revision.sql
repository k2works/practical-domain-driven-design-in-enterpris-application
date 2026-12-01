-- 下書き実績の修正（Bolt 75、US-13 AC4、CP-75-1）。取り込んだ実績の行は削除も上書きもせず、直した値を 1 回の修正につき 1 行で足す
-- （T-INV-01・07、BR-05、ADR-026）。直せるのは採用の候補の下書きで、その規則は集約と版で守る。表を足すだけで、前の版のアプリケーションは
-- 読み書きせずに動く。
CREATE TABLE tracking.draft_revision (
    id                    UUID                     NOT NULL,
    tracking_number       VARCHAR(20)              NOT NULL,
    revision_no           INTEGER                  NOT NULL,
    target_milestone_no   INTEGER                  NOT NULL,
    new_kind              VARCHAR(30)              NOT NULL,
    new_location_unlocode CHAR(5)                  NOT NULL,
    new_occurred_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    revised_by            UUID                     NOT NULL,
    revised_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_draft_revision PRIMARY KEY (id),
    CONSTRAINT fk_draft_revision_milestone FOREIGN KEY (tracking_number, target_milestone_no)
        REFERENCES tracking.milestone (tracking_number, milestone_no),
    CONSTRAINT uk_draft_revision_no UNIQUE (tracking_number, revision_no),
    CONSTRAINT ck_draft_revision_no CHECK (revision_no >= 1),
    CONSTRAINT ck_draft_revision_kind CHECK (new_kind IN (
        'PICKUP', 'RECEIPT_AT_ORIGIN', 'DEPARTURE', 'TRANSSHIPMENT', 'ARRIVAL', 'DELIVERY'))
);

COMMENT ON TABLE tracking.draft_revision IS '下書きの修正';
COMMENT ON COLUMN tracking.draft_revision.id IS '下書きの修正の ID';
COMMENT ON COLUMN tracking.draft_revision.tracking_number IS '追跡番号';
COMMENT ON COLUMN tracking.draft_revision.revision_no IS '修正番号（追跡記録の中の連番）';
COMMENT ON COLUMN tracking.draft_revision.target_milestone_no IS '対象の実績番号';
COMMENT ON COLUMN tracking.draft_revision.new_kind IS '直した後の種類';
COMMENT ON COLUMN tracking.draft_revision.new_location_unlocode IS '直した後の場所';
COMMENT ON COLUMN tracking.draft_revision.new_occurred_at IS '直した後の発生時刻';
COMMENT ON COLUMN tracking.draft_revision.revised_by IS '直した追跡管理者';
COMMENT ON COLUMN tracking.draft_revision.revised_at IS '直した時刻';
