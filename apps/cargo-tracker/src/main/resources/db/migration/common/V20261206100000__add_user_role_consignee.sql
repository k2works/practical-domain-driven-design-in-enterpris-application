-- 荷受人の役割 CONSIGNEE を足す（W14 の Bolt 91、US-19。人の決定 2026-12-06）。荷受人の企業の利用者だけが持ち、予約の参照は参照許可が根拠。
ALTER TABLE identity.user_role DROP CONSTRAINT ck_user_role_role;
ALTER TABLE identity.user_role ADD CONSTRAINT ck_user_role_role CHECK (role IN ('SHIPPER', 'SALES', 'ROUTE_DESIGNER', 'TRACKING_MANAGER',
                                                 'DATA_STEWARD', 'CUSTOMER_SUPPORT', 'SYSTEM_ADMIN', 'AUDITOR', 'CONSIGNEE'));
