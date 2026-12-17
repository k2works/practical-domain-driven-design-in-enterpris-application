-- 開発用の 2 人目の追跡管理者（W12 の CP-4、Bolt 74 の CP-74-6）。実績の訂正は、登録者と別の追跡管理者が承認する（T-INV-06）。
-- dev のときだけ Flyway の場所に足す（application-dev.properties）。共通・ベンダーの場所に置かない（DevDataLocationTest で守る）。
-- A 社（開発）に所属し、荷主 A（開発）と荷主 B（開発）を担当する。password はほかの開発用の社内の利用者と同じ固定の値（dev-password-staff）で、
-- 本物の秘密ではない。認証アプリは登録していないので、初めてのログインで登録する。
INSERT INTO identity.app_user
    (id, company_id, email, display_name, password_hash, status, version, created_at, updated_at) VALUES
    ('00000000-0000-0000-0000-000000000308', '00000000-0000-0000-0000-000000000003',
     'tracking-manager-2@dev.cargo-tracker.example', '追跡 承認（開発）',
     '{bcrypt}$2a$10$KdhLnXMR8Uw6WY7DwcSAAuHR0YJ1Xhc5waX1nfwUQqDq1unH/5GaK', 'ACTIVE', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO identity.user_role (user_id, role, granted_at) VALUES
    ('00000000-0000-0000-0000-000000000308', 'TRACKING_MANAGER', CURRENT_TIMESTAMP);

INSERT INTO identity.user_assignment (user_id, scope_kind, scope_id, granted_at) VALUES
    ('00000000-0000-0000-0000-000000000308', 'COMPANY', '00000000-0000-0000-0000-000000000001', CURRENT_TIMESTAMP),
    ('00000000-0000-0000-0000-000000000308', 'COMPANY', '00000000-0000-0000-0000-000000000002', CURRENT_TIMESTAMP);
