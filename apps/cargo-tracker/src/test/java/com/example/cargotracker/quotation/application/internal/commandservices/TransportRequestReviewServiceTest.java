package com.example.cargotracker.quotation.application.internal.commandservices;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.cargotracker.quotation.acceptance.InMemoryTransportRequestRepository;
import com.example.cargotracker.quotation.application.internal.commands.ApproveTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.commands.SendBackTransportRequestCommand;
import com.example.cargotracker.quotation.application.internal.queryservices.StaffTransportRequestScope;
import com.example.cargotracker.quotation.domain.events.TransportRequestReviewed;
import com.example.cargotracker.quotation.domain.model.aggregates.TransportRequest;
import com.example.cargotracker.quotation.domain.model.valueobjects.ReviewDecision;
import com.example.cargotracker.quotation.domain.model.valueobjects.ReviewRejection;
import com.example.cargotracker.quotation.domain.model.valueobjects.ShipmentTermsFixture;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestId;
import com.example.cargotracker.quotation.domain.model.valueobjects.TransportRequestNumber;
import com.example.cargotracker.shared.domain.AuthenticatedActor;
import com.example.cargotracker.shared.domain.AuthenticatedActorFixture;
import com.example.cargotracker.shared.domain.BusinessOperation;
import com.example.cargotracker.shared.domain.BusinessOperationEntry;
import com.example.cargotracker.shared.domain.CompanyId;
import com.example.cargotracker.shared.domain.UserId;
import com.example.cargotracker.shared.domain.UtcInstant;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransportRequestReviewServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-05T03:00:00Z");
    private static final TransportRequestNumber NUMBER = new TransportRequestNumber(2026, 1);
    private static final UserId REVIEWER = new UserId(UUID.randomUUID());
    private static final CompanyId SHIPPER_COMPANY = new CompanyId(UUID.randomUUID());
    /** 営業担当者（輸送要求の荷主企業を担当する。Bolt 38f）。 */
    private static final AuthenticatedActor OPERATOR =
            AuthenticatedActorFixture.salesHandling(REVIEWER, SHIPPER_COMPANY);

    private final List<Object> published = new ArrayList<>();
    private final List<BusinessOperationEntry> recorded = new ArrayList<>();
    private InMemoryTransportRequestRepository repository;
    private TransportRequestReviewService service;
    private TransportRequestId id;

    @BeforeEach
    void 審査中の輸送要求を保存しておく() {
        repository = new InMemoryTransportRequestRepository();
        service = new TransportRequestReviewService(
                repository,
                published::add,
                Clock.fixed(NOW, ZoneOffset.UTC),
                new StaffTransportRequestScope(repository),
                recorded::add);
        TransportRequest request = TransportRequest.submit(
                new TransportRequestId(UUID.randomUUID()),
                NUMBER,
                SHIPPER_COMPANY,
                ShipmentTermsFixture.generalCargo(),
                new UserId(UUID.randomUUID()),
                new UtcInstant(Instant.parse("2026-10-05T01:00:00Z")));
        repository.save(request);
        id = request.id();
    }

    @Test
    void 確定するとClockの時刻で記録して保存しDE02を1回だけ発行する() {
        ReviewOutcome outcome =
                service.approve(new ApproveTransportRequestCommand(NUMBER, 1, REVIEWER, "確認した"), OPERATOR);

        assertThat(outcome).isEqualTo(new ReviewOutcome.Reviewed(NUMBER, 1, ReviewDecision.APPROVED));
        assertThat(repository.findById(id).orElseThrow().reviewRecords())
                .singleElement()
                .satisfies(reviewRecord -> assertThat(reviewRecord.decidedAt()).isEqualTo(new UtcInstant(NOW)));
        assertThat(published)
                .containsExactly(
                        new TransportRequestReviewed(id.value(), 1, "APPROVED", REVIEWER, new UtcInstant(NOW)));
    }

    @Test
    void 確定は監査記録に操作者と業務番号と版と前後の状態で1件残す() {
        service.approve(new ApproveTransportRequestCommand(NUMBER, 1, REVIEWER, "確認した"), OPERATOR);

        assertThat(recorded)
                .containsExactly(new BusinessOperationEntry(
                        BusinessOperation.TRANSPORT_REQUEST_APPROVED,
                        OPERATOR,
                        NUMBER.text(),
                        1,
                        "UNDER_REVIEW",
                        "QUOTING",
                        new UtcInstant(NOW)));
    }

    @Test
    void 差戻しは監査記録に1件残し理由は写さない() {
        service.sendBack(new SendBackTransportRequestCommand(NUMBER, 1, REVIEWER, "契約条件の確認が必要", null), OPERATOR);

        assertThat(recorded)
                .containsExactly(new BusinessOperationEntry(
                        BusinessOperation.TRANSPORT_REQUEST_SENT_BACK,
                        OPERATOR,
                        NUMBER.text(),
                        1,
                        "UNDER_REVIEW",
                        "DRAFT",
                        new UtcInstant(NOW)));
    }

    @Test
    void 担当範囲の外の審査は監査の業務の操作に残さない() {
        AuthenticatedActor other = AuthenticatedActorFixture.salesHandling(REVIEWER, new CompanyId(UUID.randomUUID()));

        assertThat(service.approve(new ApproveTransportRequestCommand(NUMBER, 1, REVIEWER, "確認"), other))
                .isInstanceOf(ReviewOutcome.OutOfScope.class);
        assertThat(recorded).isEmpty();
    }

    @Test
    void 受け付けなければ保存もイベントの発行もせず理由と現在の版を返す() {
        ReviewOutcome outcome =
                service.sendBack(new SendBackTransportRequestCommand(NUMBER, 2, REVIEWER, "理由", null), OPERATOR);

        assertThat(outcome).isEqualTo(new ReviewOutcome.Rejected(ReviewRejection.STALE_VERSION, 1));
        assertThat(repository.findById(id).orElseThrow().reviewRecords()).isEmpty();
        assertThat(published).isEmpty();
        assertThat(recorded).isEmpty();
    }

    @Test
    void 業務番号の輸送要求がなければ見つからないを返す() {
        assertThat(service.approve(
                        new ApproveTransportRequestCommand(new TransportRequestNumber(2026, 99), 1, REVIEWER, "確認"),
                        OPERATOR))
                .isInstanceOf(ReviewOutcome.NotFound.class);
        assertThat(recorded).isEmpty();
    }

    @Test
    void 読み込んだ後にほかの更新が先に保存されていたら競合を返しイベントを発行しない() {
        // 審査のサービスが読み込んだ直後に、別の更新が先に保存される状況を、メモリ上の実装の版照合で作る
        InMemoryTransportRequestRepository racing = new InMemoryTransportRequestRepository() {
            @Override
            public Optional<TransportRequest> findByNumberForStaff(TransportRequestNumber number) {
                Optional<TransportRequest> loaded = super.findByNumberForStaff(number);
                TransportRequest other = super.findByNumberForStaff(number).orElseThrow();
                other.approve(1, REVIEWER, "先に確定した", new UtcInstant(NOW));
                super.update(other);
                return loaded;
            }
        };
        racing.save(repository.findById(id).orElseThrow());
        TransportRequestReviewService racingService = new TransportRequestReviewService(
                racing,
                published::add,
                Clock.fixed(NOW, ZoneOffset.UTC),
                new StaffTransportRequestScope(racing),
                recorded::add);

        assertThat(racingService.sendBack(
                        new SendBackTransportRequestCommand(NUMBER, 1, REVIEWER, "差し戻す", null), OPERATOR))
                .isInstanceOf(ReviewOutcome.Conflict.class);
        assertThat(published).isEmpty();
        assertThat(recorded).isEmpty();
        assertThat(racing.findById(id).orElseThrow().reviewRecords())
                .singleElement()
                .satisfies(reviewRecord -> assertThat(reviewRecord.rationale()).isEqualTo("先に確定した"));
    }
}
