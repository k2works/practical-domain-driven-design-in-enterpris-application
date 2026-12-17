package com.example.cargotracker.quotation.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.quotation.acceptance.InMemoryQuotationRepository;
import com.example.cargotracker.quotation.acceptance.InMemoryRequiredDocumentStorage;
import com.example.cargotracker.quotation.acceptance.InMemoryTransportRequestNumberIssuer;
import com.example.cargotracker.quotation.acceptance.InMemoryTransportRequestRepository;
import com.example.cargotracker.quotation.application.internal.commands.ResubmitTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.ReviseTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.SubmitTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.WithdrawTransportRequestCommand;
import com.example.cargotracker.quotation.domain.events.TransportRequestSubmitted;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.rules.MvpAcceptancePolicy;
import com.example.cargotracker.quotation.domain.model.rules.RequiredDocumentPolicy;
import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentMediaType;
import com.example.cargotracker.quotation.domain.model.valueobjects.DocumentType;
import com.example.cargotracker.quotation.domain.model.valueobjects.RequiredDocumentAttachment;
import com.example.cargotracker.quotation.domain.model.valueobjects.ResubmissionRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsInput;
import com.example.cargotracker.quotation.domain.model.valueobjects.SubmissionViolations.Item;
import com.example.cargotracker.quotation.domain.model.valueobjects.SubmissionViolations.Reason;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.Role;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransportRequestCommandServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-05T01:00:00Z");

    private final InMemoryTransportRequestRepository repository = new InMemoryTransportRequestRepository();
    private final InMemoryTransportRequestNumberIssuer issuer = new InMemoryTransportRequestNumberIssuer();
    private final List<Object> published = new ArrayList<>();
    private final List<BusinessOperationEntry> recorded = new ArrayList<>();
    private final InMemoryRequiredDocumentStorage storage = new InMemoryRequiredDocumentStorage();
    private final TransportRequestCommandService service = new TransportRequestCommandService(
            repository,
            new InMemoryQuotationRepository(),
            issuer,
            new MvpAcceptancePolicy(),
            new RequiredDocumentPolicy(),
            storage,
            published::add,
            Clock.fixed(NOW, ZoneOffset.UTC),
            recorded::add);

    private static RequiredDocumentAttachment pdf(DocumentType type, String fileName) {
        return new RequiredDocumentAttachment(type, fileName, "%PDF-1.7 test".getBytes(StandardCharsets.US_ASCII));
    }

    @Test
    void 書類の違反と輸送条件の不足はまとめて返し書類も業務番号も保存しない() {
        ShipmentTermsInput complete = ShipmentTermsFixture.completeInput();
        ShipmentTermsInput withoutOrigin = new ShipmentTermsInput(
                complete.consigneeCompanyId(),
                null,
                complete.destination(),
                complete.arrivalDeadline(),
                complete.cargoCategory(),
                complete.packageType(),
                complete.packageCount(),
                complete.grossWeightKg(),
                complete.volumeM3());
        RequiredDocumentAttachment text = new RequiredDocumentAttachment(
                DocumentType.COMMERCIAL_INVOICE, "invoice.pdf", "text".getBytes(StandardCharsets.UTF_8));

        SubmissionOutcome outcome = service.submit(new SubmitTransportRequestCommand(
                new CompanyId(UUID.randomUUID()), new UserId(UUID.randomUUID()), withoutOrigin, List.of(text)));

        assertThat(outcome).isInstanceOfSatisfying(SubmissionOutcome.Rejected.class, rejected -> {
            assertThat(rejected.violations().has(Item.ORIGIN, Reason.MISSING)).isTrue();
            assertThat(rejected.violations().has(Item.COMMERCIAL_INVOICE, Reason.UNSUPPORTED_FORMAT))
                    .isTrue();
        });
        assertThat(storage.count()).isZero();
        assertThat(issuer.issuedCount()).isZero();
    }

    @Test
    void 提出した書類は書類番号1から振り大きさとSHA256とオブジェクトキーを残す() {
        SubmissionOutcome.Submitted submitted =
                (SubmissionOutcome.Submitted) service.submit(new SubmitTransportRequestCommand(
                        new CompanyId(UUID.randomUUID()),
                        new UserId(UUID.randomUUID()),
                        ShipmentTermsFixture.completeInput(),
                        List.of(
                                pdf(DocumentType.COMMERCIAL_INVOICE, "invoice.pdf"),
                                pdf(DocumentType.OTHER, "memo.pdf"))));

        assertThat(repository.findById(submitted.transportRequestId()))
                .hasValueSatisfying(request -> assertThat(
                                request.currentVersion().terms().documents())
                        .satisfiesExactly(
                                first -> {
                                    assertThat(first.documentNo()).isEqualTo(1);
                                    assertThat(first.type()).isEqualTo(DocumentType.COMMERCIAL_INVOICE);
                                    assertThat(first.mediaType()).isEqualTo(DocumentMediaType.PDF);
                                    assertThat(first.sizeBytes()).isEqualTo(13);
                                    assertThat(first.sha256())
                                            .as("中身 %PDF-1.7 test の SHA-256（shasum -a 256 で求めた値。R-17）")
                                            .isEqualTo(
                                                    "eddc31937fbdaf708e866af0d20b9fb8c79dd001881c8a11e4c617f2882e779f");
                                    assertThat(first.objectKey())
                                            .startsWith("quotation/"
                                                    + submitted
                                                            .transportRequestId()
                                                            .value());
                                },
                                second -> assertThat(second.documentNo()).isEqualTo(2)));
        assertThat(storage.count()).isEqualTo(2);
    }

    @Test
    void 下書きでない輸送要求の出し直しは書類を保存する前に拒否する() {
        CompanyId shipper = new CompanyId(UUID.randomUUID());
        SubmissionOutcome.Submitted submitted =
                (SubmissionOutcome.Submitted) service.submit(new SubmitTransportRequestCommand(
                        shipper, new UserId(UUID.randomUUID()), ShipmentTermsFixture.completeInput()));

        ResubmissionOutcome outcome = service.resubmit(
                new ResubmitTransportRequestCommand(
                        submitted.number(),
                        shipper,
                        new UserId(UUID.randomUUID()),
                        ShipmentTermsFixture.completeInput(),
                        List.of(pdf(DocumentType.PACKING_LIST, "packing.pdf"))),
                ANY_ACTOR);

        assertThat(outcome).isEqualTo(new ResubmissionOutcome.Rejected(ResubmissionRejection.NOT_DRAFT));
        assertThat(storage.count()).isZero();
    }

    @Test
    void 出し直しで書類に違反があればファイルを保存しない() {
        CompanyId shipper = new CompanyId(UUID.randomUUID());
        SubmissionOutcome.Submitted submitted =
                (SubmissionOutcome.Submitted) service.submit(new SubmitTransportRequestCommand(
                        shipper, new UserId(UUID.randomUUID()), ShipmentTermsFixture.completeInput()));
        TransportRequest request =
                repository.findById(submitted.transportRequestId()).orElseThrow();
        request.sendBack(1, new UserId(UUID.randomUUID()), "書類を直してください", "", new UtcInstant(NOW));
        repository.update(request);
        RequiredDocumentAttachment text =
                new RequiredDocumentAttachment(DocumentType.OTHER, "memo.pdf", "text".getBytes(StandardCharsets.UTF_8));

        ResubmissionOutcome outcome = service.resubmit(
                new ResubmitTransportRequestCommand(
                        submitted.number(),
                        shipper,
                        new UserId(UUID.randomUUID()),
                        ShipmentTermsFixture.completeInput(),
                        List.of(pdf(DocumentType.COMMERCIAL_INVOICE, "invoice.pdf"), text)),
                ANY_ACTOR);

        assertThat(outcome).isInstanceOf(ResubmissionOutcome.Invalid.class);
        assertThat(storage.count()).as("正しい書類も保存しない（R-05）").isZero();
    }

    private final SubmitTransportRequestCommand command = new SubmitTransportRequestCommand(
            new CompanyId(UUID.randomUUID()), new UserId(UUID.randomUUID()), ShipmentTermsFixture.completeInput());

    @Test
    void 提出した輸送要求にClockの年の業務番号を振りClockの時刻で保存する() {
        SubmissionOutcome.Submitted submitted = (SubmissionOutcome.Submitted) service.submit(command);

        assertThat(submitted.number()).isEqualTo(new TransportRequestNumber(2026, 1));
        assertThat(repository.findById(submitted.transportRequestId())).hasValueSatisfying(request -> {
            assertThat(request.number()).isEqualTo(submitted.number());
            assertThat(request.currentVersion().submittedAt()).isEqualTo(new UtcInstant(NOW));
            assertThat(request.currentVersion().terms()).isEqualTo(ShipmentTermsFixture.generalCargo());
        });
    }

    @Test
    void 保存した輸送要求のDE01を1回だけ発行しイベントを残さない() {
        SubmissionOutcome.Submitted submitted = (SubmissionOutcome.Submitted) service.submit(command);

        assertThat(published)
                .containsExactly(new TransportRequestSubmitted(
                        submitted.transportRequestId().value(),
                        1,
                        command.shipperCompanyId(),
                        new UtcInstant(NOW),
                        "TR-2026-0001"));
        assertThat(repository.findById(submitted.transportRequestId()))
                .hasValueSatisfying(
                        request -> assertThat(request.domainEvents()).isEmpty());
    }

    @Test
    void 違反があれば保存も採番もイベントの発行もせずに違反を返す() {
        SubmitTransportRequestCommand incomplete = new SubmitTransportRequestCommand(
                command.shipperCompanyId(),
                command.submittedBy(),
                new ShipmentTermsInput(null, null, null, null, null, null, null, null, null));

        SubmissionOutcome outcome = service.submit(incomplete);

        assertThat(outcome)
                .isInstanceOfSatisfying(
                        SubmissionOutcome.Rejected.class,
                        rejected -> assertThat(rejected.violations().has(Item.CONSIGNEE, Reason.MISSING))
                                .isTrue());
        assertThat(repository.count()).isZero();
        assertThat(issuer.issuedCount()).isZero();
        assertThat(published).isEmpty();
    }

    // 監査記録（US-17 AC1、ADR-028。Bolt 68-1-2）

    private static final CompanyId AUDITED_SHIPPER = new CompanyId(UUID.randomUUID());
    private static final AuthenticatedActor ANY_ACTOR = new AuthenticatedActor(
            new UserId(UUID.randomUUID()), AUDITED_SHIPPER, Set.of(Role.SHIPPER), "荷主 花子", "荷主社");

    private TransportRequestNumber submitted() {
        SubmissionOutcome.Submitted outcome =
                (SubmissionOutcome.Submitted) service.submit(new SubmitTransportRequestCommand(
                        AUDITED_SHIPPER, ANY_ACTOR.userId(), ShipmentTermsFixture.completeInput()));
        return outcome.number();
    }

    private ReviseTransportRequestCommand revision(TransportRequestNumber number, int baseVersionNo) {
        return new ReviseTransportRequestCommand(
                number,
                AUDITED_SHIPPER,
                ANY_ACTOR.userId(),
                baseVersionNo,
                ShipmentTermsFixture.completeInput(),
                List.of());
    }

    private WithdrawTransportRequestCommand withdrawal(TransportRequestNumber number, int baseVersionNo) {
        return new WithdrawTransportRequestCommand(
                number, AUDITED_SHIPPER, ANY_ACTOR.userId(), baseVersionNo, "出荷を取りやめた");
    }

    @Test
    void 条件の変更は新しい版を監査記録に残す() {
        TransportRequestNumber number = submitted();

        service.revise(revision(number, 1), ANY_ACTOR);

        assertThat(recorded)
                .containsExactly(new BusinessOperationEntry(
                        BusinessOperation.TRANSPORT_REQUEST_REVISED,
                        ANY_ACTOR,
                        number.text(),
                        2,
                        "UNDER_REVIEW",
                        "UNDER_REVIEW",
                        new UtcInstant(NOW)));
    }

    @Test
    void 差戻しの後の出し直しは条件の変更として前の状態を下書きで残す() {
        TransportRequestNumber number = submitted();
        TransportRequest request =
                repository.findByNumber(number, AUDITED_SHIPPER).orElseThrow();
        request.sendBack(1, new UserId(UUID.randomUUID()), "確認が必要", "", new UtcInstant(NOW));
        repository.update(request);

        service.resubmit(
                new ResubmitTransportRequestCommand(
                        number, AUDITED_SHIPPER, ANY_ACTOR.userId(), ShipmentTermsFixture.completeInput(), List.of()),
                ANY_ACTOR);

        assertThat(recorded)
                .containsExactly(new BusinessOperationEntry(
                        BusinessOperation.TRANSPORT_REQUEST_REVISED,
                        ANY_ACTOR,
                        number.text(),
                        2,
                        "DRAFT",
                        "UNDER_REVIEW",
                        new UtcInstant(NOW)));
    }

    @Test
    void 取下げは取り下げた版を監査記録に残す() {
        TransportRequestNumber number = submitted();

        service.withdraw(withdrawal(number, 1), ANY_ACTOR);

        assertThat(recorded)
                .containsExactly(new BusinessOperationEntry(
                        BusinessOperation.TRANSPORT_REQUEST_WITHDRAWN,
                        ANY_ACTOR,
                        number.text(),
                        1,
                        "UNDER_REVIEW",
                        "WITHDRAWN",
                        new UtcInstant(NOW)));
    }

    @Test
    void 古い版と対象なしの変更と取下げは監査記録に残さない() {
        TransportRequestNumber number = submitted();
        TransportRequestNumber missing = new TransportRequestNumber(2026, 99);

        service.revise(revision(number, 9), ANY_ACTOR);
        service.revise(revision(missing, 1), ANY_ACTOR);
        service.withdraw(withdrawal(number, 9), ANY_ACTOR);
        service.withdraw(withdrawal(missing, 1), ANY_ACTOR);

        assertThat(recorded).isEmpty();
    }
}
