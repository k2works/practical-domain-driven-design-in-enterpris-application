package com.example.cargotracker.integration;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** 業務の重要操作の監査記録の契約を、ローカル起動と同じ dev プロファイルの H2 で確かめる（ADR-007、ADR-028）。 */
@SpringBootTest
@ActiveProfiles("dev")
class H2BusinessOperationAuditTest extends BusinessOperationAuditContract {}
