package com.example.cargotracker.identity.interfaces.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQuery;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailQueryService;
import com.example.cargotracker.identity.application.internal.queryservices.AuditTrailResult;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 開発環境（dev。デモ）の監査記録の欠落の点検は、アプリの起動の後の操作を対象にする。サンプルの業務データは SQL で入れるので監査記録が
 * なく、日時が起動した日からの相対なので、固定の開始時刻では日がたつと欠落として並ぶ。
 */
@SpringBootTest
@ActiveProfiles("dev")
class DevAuditCompletenessStartDevProfileTest {

    @Autowired
    AuditTrailQueryService auditTrail;

    @Test
    void devの欠落の点検の開始時刻は起動の時刻でサンプルの業務データは対象にならない() {
        Instant jvmStartedAt =
                Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime());
        LocalDate today = LocalDate.now();

        AuditTrailResult result = auditTrail.search(
                AuthenticatedActorFixture.auditor(new UserId(UUID.randomUUID()), new CompanyId(UUID.randomUUID())),
                new AuditTrailQuery(today.minusDays(29), today.plusDays(1), "", "", 1));

        assertThat(((AuditTrailResult.Found) result).inspection().since().instant())
                .isBetween(jvmStartedAt, Instant.now());
    }
}
