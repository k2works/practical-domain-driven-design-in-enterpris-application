package com.example.cargotracker.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.example.cargotracker.identity.domain.model.aggregates.AuditRecord;
import com.example.cargotracker.identity.domain.model.aggregates.AuditRecordRepository;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditAction;
import com.example.cargotracker.identity.domain.model.valueobjects.AuditTarget;
import com.example.cargotracker.quotation.application.internal.commands.ApproveTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.SubmitTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commandservices.SubmissionOutcome;
import com.example.cargotracker.quotation.application.internal.commandservices.TransportRequestCommandService;
import com.example.cargotracker.quotation.application.internal.commandservices.TransportRequestReviewService;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestQueryService;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestStatus;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.BusinessOperationRecorder;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;

/**
 * 業務の重要操作の監査記録が、業務の変更と同じトランザクションで書かれることを実データベースで確かめる契約（US-17 AC1、ADR-028）。
 * このテストはコミットするため、確かめるのはこのテストの操作者と輸送要求に限る。
 */
abstract class BusinessOperationAuditContract {

    private final UserId staff = new UserId(UUID.randomUUID());
    private final CompanyId shipperCompany = new CompanyId(UUID.randomUUID());
    private final AuthenticatedActor operator = AuthenticatedActorFixture.salesHandling(staff, shipperCompany);

    @Autowired
    TransportRequestCommandService transportRequestCommandService;

    @Autowired
    TransportRequestReviewService reviewService;

    @Autowired
    StaffTransportRequestQueryService staffTransportRequestQueryService;

    @Autowired
    BusinessOperationRecorder recorder;

    @MockitoSpyBean
    AuditRecordRepository auditRecords;

    private TransportRequestNumber submitted() {
        return ((SubmissionOutcome.Submitted) transportRequestCommandService.submit(
                        new SubmitTransportRequestCommand(shipperCompany, staff, ShipmentTermsFixture.completeInput())))
                .number();
    }

    @Test
    void 審査の確定の監査記録が対象と版と前後の状態で残る() {
        TransportRequestNumber number = submitted();

        reviewService.approve(new ApproveTransportRequestCommand(number, 1, staff, "根拠"), operator);

        assertThat(auditRecords.findByActorUserId(staff)).singleElement().satisfies(record -> {
            assertThat(record.action()).isEqualTo(AuditAction.TRANSPORT_REQUEST_APPROVED);
            assertThat(record.target())
                    .isEqualTo(new AuditTarget("TRANSPORT_REQUEST", number.text(), "1", "UNDER_REVIEW", "QUOTING"));
        });
    }

    @Test
    void 監査記録の追記が失敗すると審査の確定も戻る() {
        TransportRequestNumber number = submitted();
        doThrow(new DataAccessResourceFailureException("追記できない"))
                .when(auditRecords)
                .append(any(AuditRecord.class));
        ApproveTransportRequestCommand approve = new ApproveTransportRequestCommand(number, 1, staff, "根拠");

        assertThatThrownBy(() -> reviewService.approve(approve, operator))
                .isInstanceOf(DataAccessResourceFailureException.class);

        assertThat(staffTransportRequestQueryService
                        .findByNumber(number, operator)
                        .inScope())
                .hasValueSatisfying(request -> {
                    assertThat(request.status()).isEqualTo(TransportRequestStatus.UNDER_REVIEW);
                    assertThat(request.reviewRecords()).isEmpty();
                });
    }

    @Test
    void 業務のトランザクションの外では記録できない() {
        BusinessOperationEntry entry = new BusinessOperationEntry(
                BusinessOperation.TRANSPORT_REQUEST_APPROVED,
                operator,
                "TR-2026-9999",
                1,
                "UNDER_REVIEW",
                "QUOTING",
                new UtcInstant(Instant.parse("2026-10-05T03:00:00Z")));

        assertThatThrownBy(() -> recorder.record(entry)).isInstanceOf(IllegalTransactionStateException.class);
        assertThat(auditRecords.findByActorUserId(staff)).isEmpty();
    }
}
