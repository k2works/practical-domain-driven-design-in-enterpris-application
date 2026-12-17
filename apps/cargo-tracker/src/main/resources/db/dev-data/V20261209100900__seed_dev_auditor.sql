-- 開発用の監査担当者（監査証跡の照会 S-21 と KPI の照会 S-22 をデモで開くため）。dev のときだけ Flyway の場所に足す
-- （application-dev.properties）。共通・ベンダーの場所に置かない（ステージング・本番に開発用の利用者を作らない。DevDataLocationTest で守る）。
-- A 社（開発）に所属し、担当範囲を持たない（監査担当者はすべての企業の記録を照会する。台帳 D-175）。password は営業担当者と同じ開発用の
-- 固定の値（dev-password-staff）で、本物の秘密ではない。TOTP の秘密は ASCII の "dev-totp-secret-0309" を dev の鍵で利用者 ID を AAD に
-- して暗号化した値。平文の秘密は application-dev.properties の cargotracker.dev-login.accounts[9].totp-secret にあり、一致を
-- DevTotpCredentialsDevProfileTest で確かめる。
INSERT INTO identity.app_user
    (id, company_id, email, display_name, password_hash, status, version, created_at, updated_at) VALUES
    ('00000000-0000-0000-0000-000000000309', '00000000-0000-0000-0000-000000000003',
     'auditor@dev.cargo-tracker.example', '監査 担当（開発）',
     '{bcrypt}$2a$10$KdhLnXMR8Uw6WY7DwcSAAuHR0YJ1Xhc5waX1nfwUQqDq1unH/5GaK', 'ACTIVE', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO identity.user_role (user_id, role, granted_at) VALUES
    ('00000000-0000-0000-0000-000000000309', 'AUDITOR', CURRENT_TIMESTAMP);

INSERT INTO identity.totp_credential (user_id, secret_encrypted, last_used_step, enrolled_at) VALUES
    ('00000000-0000-0000-0000-000000000309', 'v1:HbVY6WElnx8msM3oVXHZ6amIRKnZwQr3nbZFlwIIDonbaky1obDxegQv8CgMT3Fx', 0, CURRENT_TIMESTAMP);
