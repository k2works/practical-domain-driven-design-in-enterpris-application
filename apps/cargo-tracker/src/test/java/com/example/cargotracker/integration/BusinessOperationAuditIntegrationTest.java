package com.example.cargotracker.integration;

import com.example.cargotracker.TestcontainersConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** 業務の重要操作の監査記録の契約を PostgreSQL で確かめる（ADR-028）。 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BusinessOperationAuditIntegrationTest extends BusinessOperationAuditContract {}
