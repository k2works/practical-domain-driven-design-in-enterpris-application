-- 開発用の荷受人の企業と利用者（荷受人の画面 C-12 など、W14 の US-19 をデモで開くため）。dev のときだけ Flyway の場所に足す
-- （application-dev.properties）。共通・ベンダーの場所に置かない（ステージング・本番に開発用の利用者を作らない。DevDataLocationTest で守る）。
-- 企業の ID は、サンプルの見積依頼（db/dev-data の sample_*）の荷受人の企業と同じ（...0201）。荷主が予約の荷受人として招待できる。
-- password は荷主と同じ開発用の固定の値（dev-password-shipper）で、本物の秘密ではない。TOTP の秘密は ASCII の "dev-totp-secret-0310" を
-- dev の鍵で利用者 ID を AAD にして暗号化した値。平文の秘密は application-dev.properties の
-- cargotracker.dev-login.accounts[10].totp-secret にあり、一致を DevTotpCredentialsDevProfileTest で確かめる。
INSERT INTO identity.company (id, name, kind, active, version, created_at, updated_at) VALUES
    ('00000000-0000-0000-0000-000000000201', '荷受人 A（開発）', 'CONSIGNEE', TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO identity.app_user
    (id, company_id, email, display_name, password_hash, status, version, created_at, updated_at) VALUES
    ('00000000-0000-0000-0000-000000000310', '00000000-0000-0000-0000-000000000201',
     'consignee@dev.cargo-tracker.example', '荷受 三郎（開発）',
     '{bcrypt}$2a$10$8VBArBH3isskZmY/uml47Ov2JmySt9Fg0phh4efSlzNLiBnT2KDqO', 'ACTIVE', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO identity.user_role (user_id, role, granted_at) VALUES
    ('00000000-0000-0000-0000-000000000310', 'CONSIGNEE', CURRENT_TIMESTAMP);

INSERT INTO identity.totp_credential (user_id, secret_encrypted, last_used_step, enrolled_at) VALUES
    ('00000000-0000-0000-0000-000000000310', 'v1:6QH1KwxDQy63oTcPjz03+Yze+TF0QMeYBwKfIit2rt+ht2rhiJbMxEYVrR4DC79Z', 0, CURRENT_TIMESTAMP);
