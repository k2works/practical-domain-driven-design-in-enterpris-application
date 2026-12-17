-- W12 の表に、削除禁止・追記専用の印を足す（Bolt 82、H-2。W12 の週全体レビュー）。印は表のコメントの末尾で、afterMigrate のコールバックが
-- 印のある表の権限をアプリケーション利用者から外す（DA-02、ADR-007）。表の形は変えない。アプリケーションは、この 3 表の行を DELETE せず、
-- 下書きの修正を UPDATE しない（訂正と停止期間の UPDATE は残る）。
COMMENT ON TABLE tracking.draft_revision IS '下書きの修正 [append-only]';
COMMENT ON TABLE tracking.correction IS '訂正 [no-delete]';
COMMENT ON TABLE external_data.outage IS '停止期間 [no-delete]';
